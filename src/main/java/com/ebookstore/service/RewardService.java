package com.ebookstore.service;

import com.ebookstore.dto.request.RedeemRequest;
import com.ebookstore.dto.response.OrderResponse;
import com.ebookstore.dto.response.PageResponse;
import com.ebookstore.dto.response.RewardBalanceResponse;
import com.ebookstore.dto.response.RewardTransactionResponse;
import com.ebookstore.entity.Order;
import java.util.UUID;

public interface RewardService {

    RewardBalanceResponse getBalance(UUID userId);

    PageResponse<RewardTransactionResponse> getTransactions(UUID userId, int page, int size);

    /** Applies gift points to a PENDING_PAYMENT order (public redemption API). */
    OrderResponse redeem(UUID userId, RedeemRequest request);

    /**
     * Validates and applies points to an order: balance, maximum redeemable value and non-negative amounts.
     * Points are only reserved on the order; they are deducted by {@link #deductPoints(Order)} on confirmation.
     */
    void applyPointsToOrder(Order order, int points);

    /** Deducts the redeemed points from the account once the order is confirmed (idempotent). */
    void deductPoints(Order order);

    /** Returns deducted points after an eligible cancellation (idempotent). */
    void restorePoints(Order order);
}
