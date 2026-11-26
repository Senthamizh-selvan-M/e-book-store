package com.ebookstore.service.impl;

import com.ebookstore.config.AppProperties;
import com.ebookstore.dto.request.AddCartItemRequest;
import com.ebookstore.dto.request.UpdateCartItemRequest;
import com.ebookstore.dto.response.BuyAgainResponse;
import com.ebookstore.dto.response.CartResponse;
import com.ebookstore.entity.Book;
import com.ebookstore.entity.Cart;
import com.ebookstore.entity.CartItem;
import com.ebookstore.exception.BadRequestException;
import com.ebookstore.exception.InsufficientStockException;
import com.ebookstore.exception.ResourceNotFoundException;
import com.ebookstore.mapper.CartMapper;
import com.ebookstore.repository.BookRepository;
import com.ebookstore.repository.CartRepository;
import com.ebookstore.repository.UserRepository;
import com.ebookstore.service.CartService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CartServiceImpl implements CartService {

    private final CartRepository cartRepository;
    private final BookRepository bookRepository;
    private final UserRepository userRepository;
    private final CartMapper cartMapper;
    private final int maxQuantityPerItem;

    public CartServiceImpl(CartRepository cartRepository, BookRepository bookRepository,
                           UserRepository userRepository, CartMapper cartMapper, AppProperties properties) {
        this.cartRepository = cartRepository;
        this.bookRepository = bookRepository;
        this.userRepository = userRepository;
        this.cartMapper = cartMapper;
        this.maxQuantityPerItem = properties.orders().maxQuantityPerItem();
    }

    @Override
    public CartResponse getCart(UUID userId) {
        return cartMapper.toResponse(getOrCreateCart(userId));
    }

    @Override
    public CartResponse addItem(UUID userId, AddCartItemRequest request) {
        Cart cart = getOrCreateCart(userId);
        Book book = bookRepository.findById(request.bookId())
                .orElseThrow(() -> new ResourceNotFoundException("Book not found"));
        int existing = cart.findItem(book.getId()).map(CartItem::getQuantity).orElse(0);
        int target = existing + request.quantity();
        validateQuantity(book, target);

        cart.findItem(book.getId()).ifPresentOrElse(item -> item.setQuantity(target), () -> {
            CartItem item = new CartItem();
            item.setBook(book);
            item.setQuantity(target);
            cart.addItem(item);
        });
        return cartMapper.toResponse(cart);
    }

    @Override
    public CartResponse updateItem(UUID userId, UUID bookId, UpdateCartItemRequest request) {
        Cart cart = getOrCreateCart(userId);
        CartItem item = cart.findItem(bookId).orElseThrow(() -> new ResourceNotFoundException("Book is not in the cart"));
        validateQuantity(item.getBook(), request.quantity());
        item.setQuantity(request.quantity());
        return cartMapper.toResponse(cart);
    }

    @Override
    public CartResponse removeItem(UUID userId, UUID bookId) {
        Cart cart = getOrCreateCart(userId);
        CartItem item = cart.findItem(bookId).orElseThrow(() -> new ResourceNotFoundException("Book is not in the cart"));
        cart.removeItem(item);
        return cartMapper.toResponse(cart);
    }

    @Override
    public CartResponse clear(UUID userId) {
        Cart cart = getOrCreateCart(userId);
        cart.clear();
        return cartMapper.toResponse(cart);
    }

    @Override
    public BuyAgainResponse addAvailableBooks(UUID userId, Map<UUID, Integer> bookQuantities) {
        Cart cart = getOrCreateCart(userId);
        Map<UUID, Book> books = new java.util.HashMap<>();
        bookRepository.findAllById(bookQuantities.keySet()).forEach(b -> books.put(b.getId(), b));

        List<UUID> added = new ArrayList<>();
        List<BuyAgainResponse.SkippedItem> skipped = new ArrayList<>();
        for (Map.Entry<UUID, Integer> entry : bookQuantities.entrySet()) {
            Book book = books.get(entry.getKey());
            if (book == null) {
                skipped.add(new BuyAgainResponse.SkippedItem(entry.getKey(), null, "Book is no longer available"));
                continue;
            }
            int existing = cart.findItem(book.getId()).map(CartItem::getQuantity).orElse(0);
            int limit = Math.min(book.getStockQuantity(), maxQuantityPerItem);
            int target = Math.min(existing + entry.getValue(), limit);
            if (book.getStockQuantity() <= 0) {
                skipped.add(new BuyAgainResponse.SkippedItem(book.getId(), book.getTitle(), "Out of stock"));
            } else if (target <= existing) {
                skipped.add(new BuyAgainResponse.SkippedItem(book.getId(), book.getTitle(),
                        "Maximum available quantity is already in the cart"));
            } else {
                cart.findItem(book.getId()).ifPresentOrElse(item -> item.setQuantity(target), () -> {
                    CartItem item = new CartItem();
                    item.setBook(book);
                    item.setQuantity(target);
                    cart.addItem(item);
                });
                added.add(book.getId());
            }
        }
        return new BuyAgainResponse(cartMapper.toResponse(cart), added, skipped);
    }

    private void validateQuantity(Book book, int quantity) {
        if (book.getStockQuantity() <= 0) {
            throw new InsufficientStockException("'" + book.getTitle() + "' is out of stock");
        }
        if (quantity > maxQuantityPerItem) {
            throw new BadRequestException("A maximum of " + maxQuantityPerItem + " copies per book is allowed");
        }
        if (quantity > book.getStockQuantity()) {
            throw new InsufficientStockException("Only " + book.getStockQuantity() + " copies of '"
                    + book.getTitle() + "' are available");
        }
    }

    private Cart getOrCreateCart(UUID userId) {
        return cartRepository.findByUserId(userId).orElseGet(() -> {
            Cart cart = new Cart();
            cart.setUser(userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found")));
            return cartRepository.save(cart);
        });
    }
}
