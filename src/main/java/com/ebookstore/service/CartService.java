package com.ebookstore.service;

import com.ebookstore.dto.request.AddCartItemRequest;
import com.ebookstore.dto.request.UpdateCartItemRequest;
import com.ebookstore.dto.response.BuyAgainResponse;
import com.ebookstore.dto.response.CartResponse;
import java.util.Map;
import java.util.UUID;

public interface CartService {

    CartResponse getCart(UUID userId);

    CartResponse addItem(UUID userId, AddCartItemRequest request);

    CartResponse updateItem(UUID userId, UUID bookId, UpdateCartItemRequest request);

    CartResponse removeItem(UUID userId, UUID bookId);

    CartResponse clear(UUID userId);

    /**
     * Adds as many copies of each requested book as are available (bounded by stock and the per-item maximum).
     * Books that cannot be added at all are reported as skipped instead of failing the whole request.
     *
     * @param bookQuantities requested quantity per book id (insertion order is preserved)
     */
    BuyAgainResponse addAvailableBooks(UUID userId, Map<UUID, Integer> bookQuantities);
}
