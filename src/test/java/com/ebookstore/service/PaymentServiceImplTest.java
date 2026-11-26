package com.ebookstore.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ebookstore.dto.request.PaymentInitiateRequest;
import com.ebookstore.dto.response.PaymentResponse;
import com.ebookstore.entity.Book;
import com.ebookstore.entity.Order;
import com.ebookstore.entity.Payment;
import com.ebookstore.entity.User;
import com.ebookstore.enums.OrderStatus;
import com.ebookstore.enums.PaymentMethod;
import com.ebookstore.enums.PaymentStatus;
import com.ebookstore.enums.RoleName;
import com.ebookstore.exception.BadRequestException;
import com.ebookstore.exception.DuplicateResourceException;
import com.ebookstore.exception.PaymentFailedException;
import com.ebookstore.exception.ResourceNotFoundException;
import com.ebookstore.mapper.PaymentMapper;
import com.ebookstore.repository.OrderRepository;
import com.ebookstore.repository.PaymentRepository;
import com.ebookstore.service.impl.OrderLifecycleService;
import com.ebookstore.service.impl.PaymentServiceImpl;
import com.ebookstore.testsupport.TestData;
import com.ebookstore.util.ReferenceGenerator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PaymentServiceImplTest {

    private static final Instant NOW = Instant.parse("2025-06-10T12:00:00Z");

    @Mock OrderRepository orderRepository;
    @Mock PaymentRepository paymentRepository;
    @Mock PaymentGateway gateway;
    @Mock OrderLifecycleService lifecycle;

    private PaymentServiceImpl service;
    private User user;
    private Order order;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        service = new PaymentServiceImpl(orderRepository, paymentRepository, gateway, lifecycle,
                new PaymentMapper(), new ReferenceGenerator(clock), clock);
        user = TestData.user("a@b.com", RoleName.CUSTOMER);
        Book book = TestData.book("Clean Code", "30.00", 10);
        order = TestData.order(user, OrderStatus.PENDING_PAYMENT, NOW, book, 1);
        when(orderRepository.findByIdAndUserIdForUpdate(order.getId(), user.getId())).thenReturn(Optional.of(order));
        when(paymentRepository.existsByOrderId(order.getId())).thenReturn(false);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));
    }

    private PaymentInitiateRequest card(String last4) {
        return new PaymentInitiateRequest(order.getId(), PaymentMethod.CREDIT_CARD, "Alice", last4, null, null);
    }

    @Test
    void successfulCardPaymentConfirmsOrder() {
        when(gateway.process(any())).thenReturn(PaymentGateway.Result.approved());

        PaymentResponse response = service.initiate(user.getId(), card("4242"));

        assertThat(response.status()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(response.maskedInstrument()).isEqualTo("**** 4242");
        assertThat(response.transactionReference()).startsWith("TXN-");
        verify(lifecycle).confirm(order);
    }

    @Test
    void upiPaymentIsMasked() {
        when(gateway.process(any())).thenReturn(PaymentGateway.Result.approved());
        var request = new PaymentInitiateRequest(order.getId(), PaymentMethod.UPI, null, null, "alice@upi", null);

        PaymentResponse response = service.initiate(user.getId(), request);

        assertThat(response.maskedInstrument()).isEqualTo("al***@upi");
        assertThat(response.status()).isEqualTo(PaymentStatus.SUCCESS);
    }

    @Test
    void cashOnDeliveryIsPendingCodAndConfirmed() {
        when(gateway.process(any())).thenReturn(PaymentGateway.Result.approved());
        var request = new PaymentInitiateRequest(order.getId(), PaymentMethod.CASH_ON_DELIVERY, null, null, null, null);

        PaymentResponse response = service.initiate(user.getId(), request);

        assertThat(response.status()).isEqualTo(PaymentStatus.PENDING_COD);
        assertThat(response.maskedInstrument()).isNull();
        assertThat(response.message()).contains("cash on delivery");
        verify(lifecycle).confirm(order);
    }

    @Test
    void failedPaymentIsRecordedAndOrderNotConfirmed() {
        when(gateway.process(any())).thenReturn(PaymentGateway.Result.declined("Card declined"));

        assertThatThrownBy(() -> service.initiate(user.getId(), card("0000")))
                .isInstanceOf(PaymentFailedException.class).hasMessageContaining("Card declined");

        verify(lifecycle).markPaymentFailed(order);
        verify(lifecycle, never()).confirm(any());
        assertThat(order.getPayment().getStatus()).isEqualTo(PaymentStatus.FAILED);
    }

    @Test
    void duplicatePaymentIsRejected() {
        when(paymentRepository.existsByOrderId(order.getId())).thenReturn(true);
        assertThatThrownBy(() -> service.initiate(user.getId(), card("4242")))
                .isInstanceOf(DuplicateResourceException.class);
        verify(gateway, never()).process(any());
    }

    @Test
    void orderNotAwaitingPaymentIsRejected() {
        order.setStatus(OrderStatus.CONFIRMED);
        assertThatThrownBy(() -> service.initiate(user.getId(), card("4242")))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void unknownOrderIsNotFound() {
        var request = new PaymentInitiateRequest(UUID.randomUUID(), PaymentMethod.UPI, null, null, "a@b", null);
        assertThatThrownBy(() -> service.initiate(user.getId(), request))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void cardWithoutLastFourIsRejected() {
        assertThatThrownBy(() -> service.initiate(user.getId(), card(null)))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("cardLastFour");
    }

    @Test
    void upiWithoutIdIsRejected() {
        var request = new PaymentInitiateRequest(order.getId(), PaymentMethod.UPI, null, null, null, null);
        assertThatThrownBy(() -> service.initiate(user.getId(), request))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("upiId");
    }

    @Test
    void getPaymentReturnsOwnPayment() {
        Payment payment = new Payment();
        payment.setId(UUID.randomUUID());
        payment.setOrder(order);
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setMethod(PaymentMethod.DEBIT_CARD);
        when(paymentRepository.findByIdAndUserId(payment.getId(), user.getId())).thenReturn(Optional.of(payment));

        assertThat(service.getPayment(user.getId(), payment.getId()).status()).isEqualTo(PaymentStatus.SUCCESS);
    }

    @Test
    void getPaymentOfAnotherCustomerIsNotFound() {
        UUID id = UUID.randomUUID();
        when(paymentRepository.findByIdAndUserId(id, user.getId())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getPayment(user.getId(), id)).isInstanceOf(ResourceNotFoundException.class);
    }
}
