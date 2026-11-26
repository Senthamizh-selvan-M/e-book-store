package com.ebookstore.mapper;

import com.ebookstore.dto.response.BookResponse;
import com.ebookstore.entity.Book;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.springframework.stereotype.Component;

@Component
public class BookMapper {

    private final Clock clock;

    public BookMapper(Clock clock) {
        this.clock = clock;
    }

    /** Must be called inside a transaction because category and publisher are lazy associations. */
    public BookResponse toResponse(Book b) {
        return new BookResponse(b.getId(), b.getTitle(), b.getAuthor(), b.getIsbn(), b.getDescription(),
                b.getImageUrl(), b.getPrice(), b.getStockQuantity(), b.getStockQuantity() > 0, b.getRating(),
                b.getRatingCount(), b.getSoldCount(), b.getCategory().getId(), b.getCategory().getName(),
                b.getPublisher().getId(), b.getPublisher().getName(), b.getEstimatedDeliveryDays(),
                estimatedDeliveryDate(b));
    }

    /** Tentative delivery date: today plus the book's lead time; none when the book is out of stock. */
    public LocalDate estimatedDeliveryDate(Book b) {
        return b.getStockQuantity() > 0 ? LocalDate.now(clock.withZone(ZoneOffset.UTC)).plusDays(b.getEstimatedDeliveryDays()) : null;
    }
}
