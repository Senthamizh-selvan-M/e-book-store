package com.ebookstore.service;

import com.ebookstore.dto.request.CheckoutRequest;
import com.ebookstore.dto.request.UpdateOrderStatusRequest;
import com.ebookstore.dto.response.BuyAgainResponse;
import com.ebookstore.dto.response.OrderResponse;
import com.ebookstore.dto.response.PageResponse;
import com.ebookstore.dto.response.PurchasedBookResponse;
import java.util.List;
import java.util.UUID;

public interface OrderService {

    OrderResponse checkout(UUID userId, CheckoutRequest request);

    PageResponse<OrderResponse> getOrders(UUID userId, int page, int size);

    OrderResponse getOrder(UUID userId, UUID orderId);

    OrderResponse cancelOrder(UUID userId, UUID orderId);

    BuyAgainResponse buyAgain(UUID userId, UUID orderId);

    List<PurchasedBookResponse> getPreviousPurchases(UUID userId);

    OrderResponse updateStatus(UUID orderId, UpdateOrderStatusRequest request);
}
