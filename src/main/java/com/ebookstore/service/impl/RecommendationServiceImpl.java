package com.ebookstore.service.impl;

import com.ebookstore.dto.response.RecommendationResponse;
import com.ebookstore.entity.Book;
import com.ebookstore.entity.OrderItem;
import com.ebookstore.entity.Publisher;
import com.ebookstore.enums.OrderStatus;
import com.ebookstore.mapper.BookMapper;
import com.ebookstore.repository.BookRepository;
import com.ebookstore.repository.CartRepository;
import com.ebookstore.repository.OrderItemRepository;
import com.ebookstore.service.RecommendationService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deterministic, explainable recommendations from purchase history (no external AI).
 *
 * <p>For every in-stock candidate that shares a category, author or publisher with a purchased book:
 * {@code score = 3 * categoryAffinity + 4 * authorAffinity + 1 * publisherAffinity + rating / 5}
 * where each affinity is the copies the customer bought in that dimension relative to their most-bought one
 * (0..1). Books already purchased or already in the cart are never recommended.
 */
@Service
@Transactional(readOnly = true)
public class RecommendationServiceImpl implements RecommendationService {

    static final double CATEGORY_WEIGHT = 3.0;
    static final double AUTHOR_WEIGHT = 4.0;
    static final double PUBLISHER_WEIGHT = 1.0;
    private static final UUID NIL = new UUID(0L, 0L);

    private final OrderItemRepository orderItemRepository;
    private final BookRepository bookRepository;
    private final CartRepository cartRepository;
    private final BookMapper bookMapper;

    public RecommendationServiceImpl(OrderItemRepository orderItemRepository, BookRepository bookRepository,
                                     CartRepository cartRepository, BookMapper bookMapper) {
        this.orderItemRepository = orderItemRepository;
        this.bookRepository = bookRepository;
        this.cartRepository = cartRepository;
        this.bookMapper = bookMapper;
    }

    @Override
    public List<RecommendationResponse> getRecommendations(UUID userId, int limit) {
        List<OrderItem> history = orderItemRepository.findPurchasedItemsWithBooks(userId, OrderStatus.PURCHASED);
        Set<UUID> excluded = new HashSet<>();
        excluded.add(NIL);
        cartRepository.findByUserId(userId)
                .ifPresent(cart -> cart.getItems().forEach(ci -> excluded.add(ci.getBook().getId())));

        if (history.isEmpty()) {
            return popularFallback(excluded, limit);
        }

        Map<UUID, Integer> categoryQty = new HashMap<>();
        Map<String, Integer> authorQty = new HashMap<>();
        Map<UUID, Integer> publisherQty = new HashMap<>();
        for (OrderItem item : history) {
            Book b = item.getBook();
            excluded.add(b.getId());
            categoryQty.merge(b.getCategory().getId(), item.getQuantity(), Integer::sum);
            authorQty.merge(b.getAuthor(), item.getQuantity(), Integer::sum);
            publisherQty.merge(b.getPublisher().getId(), item.getQuantity(), Integer::sum);
        }
        int maxCategory = max(categoryQty);
        int maxAuthor = max(authorQty);
        int maxPublisher = max(publisherQty);

        List<Book> candidates = bookRepository.findRecommendationCandidates(excluded, categoryQty.keySet(),
                authorQty.keySet(), publisherQty.keySet());

        List<Scored> scored = new ArrayList<>();
        for (Book c : candidates) {
            double categoryAffinity = ratio(categoryQty.get(c.getCategory().getId()), maxCategory);
            double authorAffinity = ratio(authorQty.get(c.getAuthor()), maxAuthor);
            double publisherAffinity = ratio(publisherQty.get(c.getPublisher().getId()), maxPublisher);
            double score = CATEGORY_WEIGHT * categoryAffinity + AUTHOR_WEIGHT * authorAffinity
                    + PUBLISHER_WEIGHT * publisherAffinity + c.getRating().doubleValue() / 5.0;

            List<String> reasons = new ArrayList<>();
            if (authorAffinity > 0) {
                reasons.add("You have purchased books by " + c.getAuthor());
            }
            if (categoryAffinity > 0) {
                reasons.add("You often buy " + c.getCategory().getName() + " books");
            }
            if (publisherAffinity > 0) {
                Publisher p = c.getPublisher();
                reasons.add("You have purchased from " + p.getName());
            }
            scored.add(new Scored(c, score, reasons));
        }

        return scored.stream()
                .sorted(Comparator.comparingDouble(Scored::score).reversed()
                        .thenComparing(Comparator.comparingInt((Scored s) -> s.book().getSoldCount()).reversed())
                        .thenComparing(s -> s.book().getTitle()))
                .limit(limit)
                .map(s -> new RecommendationResponse(bookMapper.toResponse(s.book()), round(s.score()), s.reasons()))
                .toList();
    }

    private List<RecommendationResponse> popularFallback(Set<UUID> excluded, int limit) {
        return bookRepository.findAll(PageRequest.of(0, limit + excluded.size(),
                        Sort.by(Sort.Direction.DESC, "soldCount").and(Sort.by(Sort.Direction.DESC, "rating"))
                                .and(Sort.by("title")))).stream()
                .filter(b -> b.getStockQuantity() > 0 && !excluded.contains(b.getId()))
                .limit(limit)
                .map(b -> new RecommendationResponse(bookMapper.toResponse(b), round(b.getRating().doubleValue()),
                        List.of("Popular with other readers")))
                .toList();
    }

    private static <K> int max(Map<K, Integer> map) {
        return map.values().stream().mapToInt(Integer::intValue).max().orElse(1);
    }

    private static double ratio(Integer value, int max) {
        return value == null || max == 0 ? 0.0 : (double) value / max;
    }

    private static BigDecimal round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    private record Scored(Book book, double score, List<String> reasons) {
    }
}
