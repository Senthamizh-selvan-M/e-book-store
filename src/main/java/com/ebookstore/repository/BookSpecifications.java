package com.ebookstore.repository;

import com.ebookstore.entity.Book;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

/** Composable catalogue filters used by the book search and browse endpoints. */
public final class BookSpecifications {

    private BookSpecifications() {
    }

    public static Specification<Book> filter(String keyword, String title, String author, String isbn,
                                             UUID categoryId, UUID publisherId,
                                             BigDecimal minPrice, BigDecimal maxPrice, Boolean inStock) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (hasText(keyword)) {
                String like = like(keyword);
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), like, '\\'),
                        cb.like(cb.lower(root.get("author")), like, '\\'),
                        cb.like(cb.lower(root.get("isbn")), like, '\\'),
                        cb.like(cb.lower(cb.coalesce(root.<String>get("description"), "")), like, '\\')));
            }
            if (hasText(title)) {
                predicates.add(cb.like(cb.lower(root.get("title")), like(title), '\\'));
            }
            if (hasText(author)) {
                predicates.add(cb.like(cb.lower(root.get("author")), like(author), '\\'));
            }
            if (hasText(isbn)) {
                String normalized = isbn.replace("-", "").trim().toLowerCase(Locale.ROOT);
                predicates.add(cb.like(cb.function("replace", String.class, cb.lower(root.get("isbn")),
                        cb.literal("-"), cb.literal("")), "%" + escape(normalized) + "%", '\\'));
            }
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (publisherId != null) {
                predicates.add(cb.equal(root.get("publisher").get("id"), publisherId));
            }
            if (minPrice != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("price"), minPrice));
            }
            if (maxPrice != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("price"), maxPrice));
            }
            if (Boolean.TRUE.equals(inStock)) {
                predicates.add(cb.greaterThan(root.get("stockQuantity"), 0));
            } else if (Boolean.FALSE.equals(inStock)) {
                predicates.add(cb.equal(root.get("stockQuantity"), 0));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String like(String value) {
        return "%" + escape(value.trim().toLowerCase(Locale.ROOT)) + "%";
    }

    /** Escapes LIKE wildcards so user input is always treated literally. */
    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
