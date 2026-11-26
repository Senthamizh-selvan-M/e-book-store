package com.ebookstore.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ebookstore.dto.request.CheckoutRequest;
import com.ebookstore.dto.request.UpdateOrderStatusRequest;
import com.ebookstore.dto.response.BuyAgainResponse;
import com.ebookstore.dto.response.OrderResponse;
import com.ebookstore.dto.response.PageResponse;
import com.ebookstore.dto.response.PurchasedBookResponse;
import com.ebookstore.entity.Address;
import com.ebookstore.entity.Book;
import com.ebookstore.entity.Cart;
import com.ebookstore.entity.CartItem;
import com.ebookstore.entity.Order;
import com.ebookstore.entity.User;
import com.ebookstore.enums.OrderStatus;
import com.ebookstore.enums.RoleName;
import com.ebookstore.exception.BadRequestException;
import com.ebookstore.exception.InsufficientStockException;
import com.ebookstore.exception.ResourceNotFoundException;
import com.ebookstore.mapper.BookMapper;
import com.ebookstore.mapper.OrderMapper;
import com.ebookstore.mapper.PaymentMapper;
import com.ebookstore.repository.AddressRepository;
import com.ebookstore.repository.BookRepository;
import com.ebookstore.repository.CartRepository;
import com.ebookstore.repository.OrderItemRepository;
import com.ebookstore.repository.OrderRepository;
import com.ebookstore.repository.PurchasedBookStat;
import com.ebookstore.service.impl.OrderLifecycleService;
import com.ebookstore.service.impl.OrderServiceImpl;
import com.ebookstore.testsupport.TestData;
import com.ebookstore.util.PricingCalculator;
import com.ebookstore.util.ReferenceGenerator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OrderServiceImplTest {

    private static final Instant NOW = Instant.parse("2025-06-10T12:00:00Z");

    @Mock OrderRepository orderRepository;
    @Mock OrderItemRepository orderItemRepository;
    @Mock CartRepository cartRepository;
    @Mock AddressRepository addressRepository;
    @Mock BookRepository bookRepository;
    @Mock CartService cartService;
    @Mock RewardService rewardService;
    @Mock OrderLifecycleService lifecycle;

    private OrderServiceImpl service;
    private User user;
    private Cart cart;
    private Book book;
    private Address address;

    @BeforeEach
    void setUp() {
        var props = TestData.props();
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        BookMapper bookMapper = new BookMapper(clock);
        service = new OrderServiceImpl(orderRepository, orderItemRepository, cartRepository, addressRepository,
                bookRepository, cartService, rewardService, lifecycle, new PricingCalculator(props),
                new ReferenceGenerator(clock), new OrderMapper(new PaymentMapper(), clock, props), bookMapper, clock);

        user = TestData.user("a@b.com", RoleName.CUSTOMER);
        book = TestData.book("Clean Code", "30.00", 10);
        cart = new Cart();
        cart.setId(UUID.randomUUID());
        cart.setUser(user);
        CartItem item = new CartItem();
        item.setBook(book);
        item.setQuantity(2);
        cart.addItem(item);

        address = new Address();
        address.setId(UUID.randomUUID());
        address.setUser(user);
        address.setFullName("Alice");
        address.setPhone("123");
        address.setAddressLine("1 Main St");
        address.setCity("Austin");
        address.setState("TX");
        address.setPostalCode("78701");
        address.setCountry("USA");

        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.of(cart));
        when(addressRepository.findByIdAndUserId(address.getId(), user.getId())).thenReturn(Optional.of(address));
        when(bookRepository.findAllByIdForUpdate(any())).thenReturn(List.of(book));
        when(orderRepository.findByUserIdAndStatusIn(any(), any())).thenReturn(List.of());
        when(orderRepository.existsByOrderNumber(any())).thenReturn(false);
        when(orderRepository.save(any(Order.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void checkoutCreatesPendingOrderAndReservesStock() {
        OrderResponse r = service.checkout(user.getId(), new CheckoutRequest(address.getId(), null));

        assertThat(r.status()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        assertThat(r.subtotal()).isEqualByComparingTo("60.00");
        assertThat(r.shippingFee()).isEqualByComparingTo("0.00");
        assertThat(r.totalAmount()).isEqualByComparingTo("60.00");
        assertThat(r.orderNumber()).startsWith("EBS-");
        assertThat(r.items()).hasSize(1);
        assertThat(book.getStockQuantity()).isEqualTo(8);
        verify(rewardService, never()).applyPointsToOrder(any(), anyInt());
    }

    @Test
    void checkoutAppliesDiscountOnLargeOrders() {
        cart.getItems().get(0).setQuantity(4); // 120.00 -> 5% off
        OrderResponse r = service.checkout(user.getId(), new CheckoutRequest(address.getId(), 0));
        assertThat(r.discountAmount()).isEqualByComparingTo("6.00");
        assertThat(r.totalAmount()).isEqualByComparingTo("114.00");
    }

    @Test
    void checkoutDelegatesPointRedemption() {
        service.checkout(user.getId(), new CheckoutRequest(address.getId(), 30));
        verify(rewardService).applyPointsToOrder(any(Order.class), eq(30));
    }

    @Test
    void checkoutCancelsSupersededPendingOrders() {
        Order stale = TestData.order(user, OrderStatus.PENDING_PAYMENT, NOW, book, 1);
        when(orderRepository.findByUserIdAndStatusIn(any(), any())).thenReturn(List.of(stale));
        service.checkout(user.getId(), new CheckoutRequest(address.getId(), null));
        verify(lifecycle).cancelPending(stale);
    }

    @Test
    void checkoutWithEmptyCartFails() {
        cart.clear();
        assertThatThrownBy(() -> service.checkout(user.getId(), new CheckoutRequest(address.getId(), null)))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("empty");
    }

    @Test
    void checkoutWithoutCartFails() {
        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.checkout(user.getId(), new CheckoutRequest(address.getId(), null)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void checkoutWithForeignAddressFails() {
        assertThatThrownBy(() -> service.checkout(user.getId(), new CheckoutRequest(UUID.randomUUID(), null)))
                .isInstanceOf(ResourceNotFoundException.class).hasMessageContaining("Address");
        verify(orderRepository, never()).save(any());
    }

    @Test
    void checkoutWithInsufficientStockFails() {
        book.setStockQuantity(1);
        assertThatThrownBy(() -> service.checkout(user.getId(), new CheckoutRequest(address.getId(), null)))
                .isInstanceOf(InsufficientStockException.class).hasMessageContaining("Only 1");
        verify(orderRepository, never()).save(any());
    }

    @Test
    void checkoutWithDeletedBookFails() {
        when(bookRepository.findAllByIdForUpdate(any())).thenReturn(List.of());
        assertThatThrownBy(() -> service.checkout(user.getId(), new CheckoutRequest(address.getId(), null)))
                .isInstanceOf(InsufficientStockException.class);
    }

    @Test
    void ordersArePaged() {
        Order o = TestData.order(user, OrderStatus.CONFIRMED, NOW, book, 1);
        when(orderRepository.findByUserId(any(), any(Pageable.class)))
                .thenAnswer(i -> new PageImpl<>(List.of(o), i.getArgument(1), 1));
        PageResponse<OrderResponse> page = service.getOrders(user.getId(), 0, 10);
        assertThat(page.content()).hasSize(1);
        assertThat(page.totalElements()).isEqualTo(1);
    }

    @Test
    void getOrderReturnsOwnOrderOrNotFound() {
        Order o = TestData.order(user, OrderStatus.CONFIRMED, NOW, book, 1);
        when(orderRepository.findByIdAndUserId(o.getId(), user.getId())).thenReturn(Optional.of(o));
        assertThat(service.getOrder(user.getId(), o.getId()).orderNumber()).isEqualTo(o.getOrderNumber());
        UUID other = UUID.randomUUID();
        assertThatThrownBy(() -> service.getOrder(user.getId(), other)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void cancelDelegatesToLifecycle() {
        Order o = TestData.order(user, OrderStatus.CONFIRMED, NOW, book, 1);
        when(orderRepository.findByIdAndUserIdForUpdate(o.getId(), user.getId())).thenReturn(Optional.of(o));
        service.cancelOrder(user.getId(), o.getId());
        verify(lifecycle).cancel(o);
    }

    @Test
    void cancelUnknownOrderIsNotFound() {
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> service.cancelOrder(user.getId(), id)).isInstanceOf(ResourceNotFoundException.class);
        verify(lifecycle, never()).cancel(any());
    }

    @Test
    void buyAgainAddsBooksOfPreviousOrder() {
        Order o = TestData.order(user, OrderStatus.DELIVERED, NOW.minusSeconds(86400), book, 3);
        when(orderRepository.findByIdAndUserId(o.getId(), user.getId())).thenReturn(Optional.of(o));
        BuyAgainResponse expected = new BuyAgainResponse(null, List.of(book.getId()), List.of());
        when(cartService.addAvailableBooks(user.getId(), Map.of(book.getId(), 3))).thenReturn(expected);

        assertThat(service.buyAgain(user.getId(), o.getId())).isSameAs(expected);
    }

    @Test
    void buyAgainOfUnknownOrderIsNotFound() {
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> service.buyAgain(user.getId(), id)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void previousPurchasesAreMappedWithBooks() {
        when(orderItemRepository.findPurchasedBookStats(any(), any()))
                .thenReturn(List.of(new PurchasedBookStat(book.getId(), 3L, NOW)));
        when(bookRepository.findAllById(any())).thenReturn(List.of(book));

        List<PurchasedBookResponse> result = service.getPreviousPurchases(user.getId());

        assertThat(result).hasSize(1);
        assertThat(result.get(0).timesPurchased()).isEqualTo(3);
        assertThat(result.get(0).book().title()).isEqualTo("Clean Code");
    }

    @Test
    void updateStatusFollowsFulfilmentFlow() {
        Order o = TestData.order(user, OrderStatus.CONFIRMED, NOW, book, 1);
        when(orderRepository.findById(o.getId())).thenReturn(Optional.of(o));

        assertThat(service.updateStatus(o.getId(), new UpdateOrderStatusRequest(OrderStatus.PROCESSING)).status())
                .isEqualTo(OrderStatus.PROCESSING);
        service.updateStatus(o.getId(), new UpdateOrderStatusRequest(OrderStatus.SHIPPED));
        service.updateStatus(o.getId(), new UpdateOrderStatusRequest(OrderStatus.DELIVERED));
        assertThat(o.getStatus()).isEqualTo(OrderStatus.DELIVERED);
    }

    @Test
    void updateStatusRejectsInvalidTransitions() {
        Order o = TestData.order(user, OrderStatus.CONFIRMED, NOW, book, 1);
        when(orderRepository.findById(o.getId())).thenReturn(Optional.of(o));
        assertThatThrownBy(() -> service.updateStatus(o.getId(), new UpdateOrderStatusRequest(OrderStatus.DELIVERED)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.updateStatus(o.getId(), new UpdateOrderStatusRequest(OrderStatus.CANCELLED)))
                .isInstanceOf(BadRequestException.class);
        UUID missing = UUID.randomUUID();
        assertThatThrownBy(() -> service.updateStatus(missing, new UpdateOrderStatusRequest(OrderStatus.PROCESSING)))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
