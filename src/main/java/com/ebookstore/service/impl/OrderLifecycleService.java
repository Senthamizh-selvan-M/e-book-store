package com.ebookstore.service.impl;

import com.ebookstore.config.AppProperties;
import com.ebookstore.entity.Book;
import com.ebookstore.entity.Order;
import com.ebookstore.entity.OrderItem;
import com.ebookstore.entity.Payment;
import com.ebookstore.enums.OrderStatus;
import com.ebookstore.enums.PaymentStatus;
import com.ebookstore.exception.OrderCancellationException;
import com.ebookstore.repository.BookRepository;
import com.ebookstore.repository.CartRepository;
import com.ebookstore.repository.PaymentRepository;
import com.ebookstore.service.RewardService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Single implementation of the order state transitions and their side effects (stock, gift points, payment,
 * cart). Shared by the order and payment services so the rules cannot drift apart. Every method must be called
 * inside the caller's transaction.
 */
@Service
public class OrderLifecycleService {

    private static final Logger log = LoggerFactory.getLogger(OrderLifecycleService.class);

    private final BookRepository bookRepository;
    private final CartRepository cartRepository;
    private final PaymentRepository paymentRepository;
    private final RewardService rewardService;
    private final Clock clock;
    private final Duration cancellationWindow;

    public OrderLifecycleService(BookRepository bookRepository, CartRepository cartRepository,
                                 PaymentRepository paymentRepository, RewardService rewardService, Clock clock,
                                 AppProperties properties) {
        this.bookRepository = bookRepository;
        this.cartRepository = cartRepository;
        this.paymentRepository = paymentRepository;
        this.rewardService = rewardService;
        this.clock = clock;
        this.cancellationWindow = Duration.ofHours(properties.orders().cancellationWindowHours());
    }

    /** Payment succeeded (or COD chosen): confirm the order, deduct points, update sales, tidy the cart. */
    public void confirm(Order order) {
        Map<UUID, Book> books = lockBooks(order);
        rewardService.deductPoints(order);
        order.setStatus(OrderStatus.CONFIRMED);
        order.setConfirmedAt(Instant.now(clock));
        order.getItems().forEach(item -> {
            Book book = books.get(item.getBook().getId());
            book.setSoldCount(book.getSoldCount() + item.getQuantity());
        });
        Set<UUID> orderedBookIds = books.keySet();
        cartRepository.findByUserId(order.getUser().getId()).ifPresent(cart ->
                cart.getItems().removeIf(ci -> orderedBookIds.contains(ci.getBook().getId())));
        log.info("Order confirmed orderNumber={}", order.getOrderNumber());
    }

    /** Payment failed: the order is never confirmed and the reserved stock goes back on the shelf. */
    public void markPaymentFailed(Order order) {
        releaseStock(order);
        order.setStatus(OrderStatus.PAYMENT_FAILED);
        log.info("Order payment failed orderNumber={}", order.getOrderNumber());
    }

    /** Cancels an unpaid order without the customer-facing rules (superseded or abandoned checkout). */
    public void cancelPending(Order order) {
        releaseStock(order);
        order.setStatus(OrderStatus.CANCELLED);
        order.setCancelledAt(Instant.now(clock));
        log.info("Pending order cancelled orderNumber={}", order.getOrderNumber());
    }

    /** Customer cancellation: allowed within the 48 hour window and before delivery. */
    public void cancel(Order order) {
        OrderStatus status = order.getStatus();
        if (status == OrderStatus.CANCELLED) {
            throw new OrderCancellationException("Order is already cancelled");
        }
        if (status == OrderStatus.DELIVERED) {
            throw new OrderCancellationException("Delivered orders cannot be cancelled");
        }
        if (!OrderStatus.CANCELLABLE.contains(status)) {
            throw new OrderCancellationException("Orders with status " + status + " cannot be cancelled");
        }
        Instant now = Instant.now(clock);
        if (now.isAfter(order.getPlacedAt().plus(cancellationWindow))) {
            throw new OrderCancellationException("Orders can only be cancelled within "
                    + cancellationWindow.toHours() + " hours of purchase");
        }

        boolean wasPurchased = OrderStatus.PURCHASED.contains(status);
        Map<UUID, Book> books = lockBooks(order);
        for (OrderItem item : order.getItems()) {
            Book book = books.get(item.getBook().getId());
            book.setStockQuantity(book.getStockQuantity() + item.getQuantity());
            if (wasPurchased) {
                book.setSoldCount(Math.max(0, book.getSoldCount() - item.getQuantity()));
            }
        }
        rewardService.restorePoints(order);
        paymentRepository.findByOrderId(order.getId()).ifPresent(this::reversePayment);

        order.setStatus(OrderStatus.CANCELLED);
        order.setCancelledAt(now);
        log.info("Order cancelled orderNumber={}", order.getOrderNumber());
    }

    private void reversePayment(Payment payment) {
        if (payment.getStatus() == PaymentStatus.SUCCESS) {
            payment.setStatus(PaymentStatus.REFUNDED);
            payment.setRefundedAt(Instant.now(clock));
        } else if (payment.getStatus() == PaymentStatus.PENDING_COD || payment.getStatus() == PaymentStatus.PENDING) {
            payment.setStatus(PaymentStatus.CANCELLED);
        }
    }

    private void releaseStock(Order order) {
        Map<UUID, Book> books = lockBooks(order);
        for (OrderItem item : order.getItems()) {
            Book book = books.get(item.getBook().getId());
            book.setStockQuantity(book.getStockQuantity() + item.getQuantity());
        }
    }

    /** Locks the order's books (ordered by id) so stock and sales counters change atomically. */
    private Map<UUID, Book> lockBooks(Order order) {
        List<UUID> ids = order.getItems().stream().map(i -> i.getBook().getId()).distinct().toList();
        return bookRepository.findAllByIdForUpdate(ids).stream()
                .collect(Collectors.toMap(Book::getId, Function.identity()));
    }
}
