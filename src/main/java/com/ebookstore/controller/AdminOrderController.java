package com.ebookstore.controller;

import com.ebookstore.dto.request.UpdateOrderStatusRequest;
import com.ebookstore.dto.response.OrderResponse;
import com.ebookstore.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin", description = "Administrative operations (ADMIN role)")
public class AdminOrderController {

    private final OrderService orderService;

    public AdminOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @Operation(summary = "Advance the fulfilment status of an order (ADMIN only)",
            description = "Allowed transitions: CONFIRMED -> PROCESSING -> SHIPPED -> DELIVERED. 403 for non-admin users.")
    @PatchMapping("/orders/{orderId}/status")
    public OrderResponse updateStatus(@PathVariable UUID orderId, @Valid @RequestBody UpdateOrderStatusRequest request) {
        return orderService.updateStatus(orderId, request);
    }
}
