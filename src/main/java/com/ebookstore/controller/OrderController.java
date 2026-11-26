package com.ebookstore.controller;

import com.ebookstore.dto.request.CheckoutRequest;
import com.ebookstore.dto.response.BuyAgainResponse;
import com.ebookstore.dto.response.OrderResponse;
import com.ebookstore.dto.response.PageResponse;
import com.ebookstore.dto.response.PurchasedBookResponse;
import com.ebookstore.security.AuthenticatedUser;
import com.ebookstore.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orders")
@Tag(name = "Orders", description = "Checkout, order history, buy again and cancellation")
@Validated
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @Operation(summary = "Create an order from the cart",
            description = "Validates the cart, address ownership and stock, reserves stock, optionally applies gift points "
                    + "and returns a PENDING_PAYMENT order. Pay it with POST /api/v1/payments/initiate. "
                    + "409 insufficient stock, 400 empty cart / invalid points, 404 unknown address.")
    @PostMapping("/checkout")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse checkout(@AuthenticationPrincipal AuthenticatedUser user,
                                  @Valid @RequestBody CheckoutRequest request) {
        return orderService.checkout(user.id(), request);
    }

    @Operation(summary = "Order history of the authenticated customer (newest first)")
    @GetMapping
    public PageResponse<OrderResponse> getOrders(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Parameter(description = "Zero-based page index") @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size (max 100)") @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        return orderService.getOrders(user.id(), page, size);
    }

    @Operation(summary = "Previously purchased books", description = "Distinct books from confirmed orders, most recent first.")
    @GetMapping("/previous-purchases")
    public List<PurchasedBookResponse> getPreviousPurchases(@AuthenticationPrincipal AuthenticatedUser user) {
        return orderService.getPreviousPurchases(user.id());
    }

    @Operation(summary = "Get order details")
    @GetMapping("/{orderId}")
    public OrderResponse getOrder(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID orderId) {
        return orderService.getOrder(user.id(), orderId);
    }

    @Operation(summary = "Cancel an order within 48 hours of purchase",
            description = "Restores stock and redeemed gift points and refunds/cancels the payment. "
                    + "422 when older than 48 hours, delivered or already cancelled.")
    @PostMapping("/{orderId}/cancel")
    public OrderResponse cancel(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID orderId) {
        return orderService.cancelOrder(user.id(), orderId);
    }

    @Operation(summary = "Buy again: add the books of a previous order to the cart",
            description = "Out-of-stock books are skipped and reported; quantities are limited to the available stock.")
    @PostMapping("/{orderId}/buy-again")
    public BuyAgainResponse buyAgain(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID orderId) {
        return orderService.buyAgain(user.id(), orderId);
    }
}
