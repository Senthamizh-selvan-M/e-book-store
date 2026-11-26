package com.ebookstore.service.impl;

import com.ebookstore.dto.request.CheckoutRequest;
import com.ebookstore.dto.request.UpdateOrderStatusRequest;
import com.ebookstore.dto.response.BookResponse;
import com.ebookstore.dto.response.BuyAgainResponse;
import com.ebookstore.dto.response.OrderResponse;
import com.ebookstore.dto.response.PageResponse;
import com.ebookstore.dto.response.PurchasedBookResponse;
import com.ebookstore.entity.Address;
import com.ebookstore.entity.Book;
import com.ebookstore.entity.Cart;
import com.ebookstore.entity.CartItem;
import com.ebookstore.entity.Order;
import com.ebookstore.entity.OrderItem;
import com.ebookstore.entity.ShippingAddress;
import com.ebookstore.enums.OrderStatus;
import com.ebookstore.exception.BadRequestException;
import com.ebookstore.exception.InsufficientStockException;
import com.ebookstore.exception.ResourceNotFoundException;
import com.ebookstore.mapper.BookMapper;
import com.ebookstore.mapper.OrderMapper;
import com.ebookstore.repository.AddressRepository;
import com.ebookstore.repository.BookRepository;
import com.ebookstore.repository.CartRepository;
import com.ebookstore.repository.OrderItemRepository;
import com.ebookstore.repository.OrderRepository;
import com.ebookstore.repository.PurchasedBookStat;
import com.ebookstore.service.CartService;
import com.ebookstore.service.OrderService;
import com.ebookstore.service.RewardService;
import com.ebookstore.util.PricingCalculator;
import com.ebookstore.util.ReferenceGenerator;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderServiceImpl implements OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderServiceImpl.class);

    /** Fulfilment steps an administrator may perform: status -> required current status. */
    private static final Map<OrderStatus, OrderStatus> FULFILMENT_FLOW = new EnumMap<>(Map.of(
            OrderStatus.PROCESSING, OrderStatus.CONFIRMED,
            OrderStatus.SHIPPED, OrderStatus.PROCESSING,
            OrderStatus.DELIVERED, OrderStatus.SHIPPED));

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final CartRepository cartRepository;
    private final AddressRepository addressRepository;
    private final BookRepository bookRepository;
    private final CartService cartService;
    private final RewardService rewardService;
    private final OrderLifecycleService lifecycle;
    private final PricingCalculator pricingCalculator;
    private final ReferenceGenerator referenceGenerator;
    private final OrderMapper orderMapper;
    private final BookMapper bookMapper;
    private final Clock clock;

    public OrderServiceImpl(OrderRepository orderRepository, OrderItemRepository orderItemRepository,
                            CartRepository cartRepository, AddressRepository addressRepository,
                            BookRepository bookRepository, CartService cartService, RewardService rewardService,
                            OrderLifecycleService lifecycle, PricingCalculator pricingCalculator,
                            ReferenceGenerator referenceGenerator, OrderMapper orderMapper, BookMapper bookMapper,
                            Clock clock) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.cartRepository = cartRepository;
        this.addressRepository = addressRepository;
        this.bookRepository = bookRepository;
        this.cartService = cartService;
        this.rewardService = rewardService;
        this.lifecycle = lifecycle;
        this.pricingCalculator = pricingCalculator;
        this.referenceGenerator = referenceGenerator;
        this.orderMapper = orderMapper;
        this.bookMapper = bookMapper;
        this.clock = clock;
    }

    /**
     * Creates a PENDING_PAYMENT order from the cart and reserves stock under pessimistic row locks.
     * Any validation failure rolls the whole transaction back, so nothing is reserved.
     */
    @Override
    @Transactional
    public OrderResponse checkout(UUID userId, CheckoutRequest request) {
        Cart cart = cartRepository.findByUserId(userId)
                .orElseThrow(() -> new BadRequestException("Your cart is empty"));
        if (cart.getItems().isEmpty()) {
            throw new BadRequestException("Your cart is empty");
        }
        Address address = addressRepository.findByIdAndUserId(request.addressId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Address not found"));

        // A new checkout supersedes any unpaid order of the customer: release its reserved stock first.
        orderRepository.findByUserIdAndStatusIn(userId, Set.of(OrderStatus.PENDING_PAYMENT))
                .forEach(lifecycle::cancelPending);

        Map<UUID, Integer> requested = new LinkedHashMap<>();
        cart.getItems().forEach(ci -> requested.merge(ci.getBook().getId(), ci.getQuantity(), Integer::sum));
        Map<UUID, Book> books = bookRepository.findAllByIdForUpdate(requested.keySet()).stream()
                .collect(Collectors.toMap(Book::getId, Function.identity()));

        Order order = new Order();
        order.setUser(cart.getUser());
        order.setOrderNumber(newOrderNumber());
        order.setShippingAddress(ShippingAddress.from(address));
        order.setPlacedAt(Instant.now(clock));

        BigDecimal subtotal = BigDecimal.ZERO;
        for (CartItem ci : cart.getItems()) {
            Book book = books.get(ci.getBook().getId());
            if (book == null || book.getStockQuantity() < ci.getQuantity()) {
                int available = book == null ? 0 : book.getStockQuantity();
                throw new InsufficientStockException("Only " + available + " copies of '"
                        + ci.getBook().getTitle() + "' are available");
            }
            book.setStockQuantity(book.getStockQuantity() - ci.getQuantity());

            OrderItem item = new OrderItem();
            item.setBook(book);
            item.setTitle(book.getTitle());
            item.setAuthor(book.getAuthor());
            item.setUnitPrice(book.getPrice());
            item.setQuantity(ci.getQuantity());
            item.setLineTotal(book.getPrice().multiply(BigDecimal.valueOf(ci.getQuantity())));
            order.addItem(item);
            subtotal = subtotal.add(item.getLineTotal());
        }

        PricingCalculator.Pricing pricing = pricingCalculator.calculate(subtotal);
        order.setSubtotal(pricing.subtotal());
        order.setDiscountAmount(pricing.discount());
        order.setShippingFee(pricing.shippingFee());
        order.recalculateTotal();
        order.setStatus(OrderStatus.PENDING_PAYMENT);

        int points = request.pointsToRedeem() == null ? 0 : request.pointsToRedeem();
        if (points > 0) {
            rewardService.applyPointsToOrder(order, points);
        }
        Order saved = orderRepository.save(order);
        log.info("Order created orderNumber={} total={}", saved.getOrderNumber(), saved.getTotalAmount());
        return orderMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> getOrders(UUID userId, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "placedAt").and(Sort.by("id")));
        return PageResponse.of(orderRepository.findByUserId(userId, pageable).map(orderMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public OrderResponse getOrder(UUID userId, UUID orderId) {
        return orderMapper.toResponse(orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found")));
    }

    @Override
    @Transactional
    public OrderResponse cancelOrder(UUID userId, UUID orderId) {
        Order order = orderRepository.findByIdAndUserIdForUpdate(orderId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        lifecycle.cancel(order);
        return orderMapper.toResponse(order);
    }

    @Override
    @Transactional
    public BuyAgainResponse buyAgain(UUID userId, UUID orderId) {
        Order order = orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        Map<UUID, Integer> quantities = new LinkedHashMap<>();
        order.getItems().forEach(i -> quantities.merge(i.getBook().getId(), i.getQuantity(), Integer::sum));
        return cartService.addAvailableBooks(userId, quantities);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PurchasedBookResponse> getPreviousPurchases(UUID userId) {
        List<PurchasedBookStat> stats = orderItemRepository.findPurchasedBookStats(userId, OrderStatus.PURCHASED);
        Map<UUID, Book> books = new HashMap<>();
        bookRepository.findAllById(stats.stream().map(PurchasedBookStat::bookId).toList())
                .forEach(b -> books.put(b.getId(), b));
        return stats.stream().map(s -> {
            BookResponse book = bookMapper.toResponse(books.get(s.bookId()));
            return new PurchasedBookResponse(book, s.timesPurchased(), s.lastPurchasedAt());
        }).toList();
    }

    @Override
    @Transactional
    public OrderResponse updateStatus(UUID orderId, UpdateOrderStatusRequest request) {
        OrderStatus required = FULFILMENT_FLOW.get(request.status());
        if (required == null) {
            throw new BadRequestException("Status can only be set to PROCESSING, SHIPPED or DELIVERED");
        }
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        if (order.getStatus() != required) {
            throw new BadRequestException("Order must be " + required + " before it can be set to " + request.status());
        }
        order.setStatus(request.status());
        log.info("Order status updated orderNumber={} status={}", order.getOrderNumber(), request.status());
        return orderMapper.toResponse(order);
    }

    private String newOrderNumber() {
        String number;
        do {
            number = referenceGenerator.newOrderNumber();
        } while (orderRepository.existsByOrderNumber(number));
        return number;
    }
}
