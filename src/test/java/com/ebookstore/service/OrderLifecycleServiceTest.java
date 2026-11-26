package com.ebookstore.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ebookstore.entity.Book;
import com.ebookstore.entity.Cart;
import com.ebookstore.entity.CartItem;
import com.ebookstore.entity.Order;
import com.ebookstore.entity.Payment;
import com.ebookstore.entity.User;
import com.ebookstore.enums.OrderStatus;
import com.ebookstore.enums.PaymentStatus;
import com.ebookstore.enums.RoleName;
import com.ebookstore.exception.OrderCancellationException;
import com.ebookstore.repository.BookRepository;
import com.ebookstore.repository.CartRepository;
import com.ebookstore.repository.PaymentRepository;
import com.ebookstore.service.impl.OrderLifecycleService;
import com.ebookstore.testsupport.TestData;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OrderLifecycleServiceTest {

    private static final Instant NOW = Instant.parse("2025-06-10T12:00:00Z");

    @Mock BookRepository bookRepository;
    @Mock CartRepository cartRepository;
    @Mock PaymentRepository paymentRepository;
    @Mock RewardService rewardService;

    private OrderLifecycleService lifecycle;
    private User user;
    private Book book;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        lifecycle = new OrderLifecycleService(bookRepository, cartRepository, paymentRepository, rewardService,
                clock, TestData.props());
        user = TestData.user("a@b.com", RoleName.CUSTOMER);
        book = TestData.book("Clean Code", "30.00", 10);
        book.setSoldCount(5);
        when(bookRepository.findAllByIdForUpdate(any())).thenReturn(List.of(book));
    }

    private Order order(OrderStatus status, Instant placedAt) {
        return TestData.order(user, status, placedAt, book, 2);
    }

    @Test
    void confirmUpdatesStatusSalesAndCart() {
        Order order = order(OrderStatus.PENDING_PAYMENT, NOW);
        Cart cart = new Cart();
        CartItem item = new CartItem();
        item.setBook(book);
        cart.getItems().add(item);
        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.of(cart));

        lifecycle.confirm(order);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(order.getConfirmedAt()).isEqualTo(NOW);
        assertThat(book.getSoldCount()).isEqualTo(7);
        assertThat(cart.getItems()).isEmpty();
        verify(rewardService).deductPoints(order);
    }

    @Test
    void confirmWithoutCartStillConfirms() {
        Order order = order(OrderStatus.PENDING_PAYMENT, NOW);
        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        lifecycle.confirm(order);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
    }

    @Test
    void markPaymentFailedReleasesStock() {
        Order order = order(OrderStatus.PENDING_PAYMENT, NOW);
        lifecycle.markPaymentFailed(order);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAYMENT_FAILED);
        assertThat(book.getStockQuantity()).isEqualTo(12);
    }

    @Test
    void cancelPendingReleasesStockAndCancels() {
        Order order = order(OrderStatus.PENDING_PAYMENT, NOW);
        lifecycle.cancelPending(order);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getCancelledAt()).isEqualTo(NOW);
        assertThat(book.getStockQuantity()).isEqualTo(12);
    }

    @Test
    void cancelWithinWindowRestoresStockPointsAndRefunds() {
        Order order = order(OrderStatus.CONFIRMED, NOW.minusSeconds(47 * 3600));
        Payment payment = new Payment();
        payment.setStatus(PaymentStatus.SUCCESS);
        when(paymentRepository.findByOrderId(order.getId())).thenReturn(Optional.of(payment));

        lifecycle.cancel(order);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getCancelledAt()).isEqualTo(NOW);
        assertThat(book.getStockQuantity()).isEqualTo(12);
        assertThat(book.getSoldCount()).isEqualTo(3);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(payment.getRefundedAt()).isEqualTo(NOW);
        verify(rewardService).restorePoints(order);
    }

    @Test
    void cancelCodPaymentMarksPaymentCancelled() {
        Order order = order(OrderStatus.CONFIRMED, NOW.minusSeconds(3600));
        Payment payment = new Payment();
        payment.setStatus(PaymentStatus.PENDING_COD);
        when(paymentRepository.findByOrderId(order.getId())).thenReturn(Optional.of(payment));
        lifecycle.cancel(order);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
    }

    @Test
    void cancelWithoutPaymentIsAllowed() {
        Order order = order(OrderStatus.PROCESSING, NOW.minusSeconds(3600));
        when(paymentRepository.findByOrderId(order.getId())).thenReturn(Optional.empty());
        lifecycle.cancel(order);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void cancelAfterWindowIsRejected() {
        Order order = order(OrderStatus.CONFIRMED, NOW.minusSeconds(49 * 3600));
        assertThatThrownBy(() -> lifecycle.cancel(order))
                .isInstanceOf(OrderCancellationException.class).hasMessageContaining("48");
        assertThat(book.getStockQuantity()).isEqualTo(10);
    }

    @Test
    void cancelDeliveredIsRejected() {
        Order order = order(OrderStatus.DELIVERED, NOW.minusSeconds(3600));
        assertThatThrownBy(() -> lifecycle.cancel(order))
                .isInstanceOf(OrderCancellationException.class).hasMessageContaining("Delivered");
    }

    @Test
    void duplicateCancelIsRejected() {
        Order order = order(OrderStatus.CANCELLED, NOW.minusSeconds(3600));
        assertThatThrownBy(() -> lifecycle.cancel(order))
                .isInstanceOf(OrderCancellationException.class).hasMessageContaining("already cancelled");
    }

    @Test
    void cancelCreatedOrFailedIsRejected() {
        assertThatThrownBy(() -> lifecycle.cancel(order(OrderStatus.CREATED, NOW)))
                .isInstanceOf(OrderCancellationException.class);
        assertThatThrownBy(() -> lifecycle.cancel(order(OrderStatus.PAYMENT_FAILED, NOW)))
                .isInstanceOf(OrderCancellationException.class);
    }
}
