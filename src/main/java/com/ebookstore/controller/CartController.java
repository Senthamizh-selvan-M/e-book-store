package com.ebookstore.controller;

import com.ebookstore.dto.request.AddCartItemRequest;
import com.ebookstore.dto.request.UpdateCartItemRequest;
import com.ebookstore.dto.response.CartResponse;
import com.ebookstore.security.AuthenticatedUser;
import com.ebookstore.service.CartService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/cart")
@Tag(name = "Shopping Cart", description = "Customer shopping cart")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @Operation(summary = "Get the customer's cart with totals")
    @GetMapping
    public CartResponse getCart(@AuthenticationPrincipal AuthenticatedUser user) {
        return cartService.getCart(user.id());
    }

    @Operation(summary = "Add a book to the cart",
            description = "Adding a book that is already in the cart increases its quantity. "
                    + "409 when stock is insufficient, 404 when the book does not exist.")
    @PostMapping("/items")
    public CartResponse addItem(@AuthenticationPrincipal AuthenticatedUser user,
                                @Valid @RequestBody AddCartItemRequest request) {
        return cartService.addItem(user.id(), request);
    }

    @Operation(summary = "Set the quantity of a cart item")
    @PutMapping("/items/{bookId}")
    public CartResponse updateItem(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID bookId,
                                   @Valid @RequestBody UpdateCartItemRequest request) {
        return cartService.updateItem(user.id(), bookId, request);
    }

    @Operation(summary = "Remove a book from the cart")
    @DeleteMapping("/items/{bookId}")
    public CartResponse removeItem(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID bookId) {
        return cartService.removeItem(user.id(), bookId);
    }

    @Operation(summary = "Clear the cart")
    @DeleteMapping
    public CartResponse clear(@AuthenticationPrincipal AuthenticatedUser user) {
        return cartService.clear(user.id());
    }
}
