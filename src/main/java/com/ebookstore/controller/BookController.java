package com.ebookstore.controller;

import com.ebookstore.dto.request.BookBrowseCriteria;
import com.ebookstore.dto.request.BookSearchCriteria;
import com.ebookstore.dto.response.BookResponse;
import com.ebookstore.dto.response.PageResponse;
import com.ebookstore.service.BookService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import org.springdoc.core.annotations.ParameterObject;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/books")
@Tag(name = "Books", description = "Catalogue browsing, search and related books")
@SecurityRequirements
@Validated
public class BookController {

    private final BookService bookService;

    public BookController(BookService bookService) {
        this.bookService = bookService;
    }

    @Operation(summary = "List books (paginated, filterable, sortable)",
            description = "Filters: categoryId, publisherId, minPrice, maxPrice, inStock. Sort by title, price, rating or popularity.")
    @GetMapping
    public PageResponse<BookResponse> getBooks(@Valid @ParameterObject BookSearchCriteria criteria) {
        return bookService.search(new BookSearchCriteria(null, null, null, null, criteria.categoryId(),
                criteria.publisherId(), criteria.minPrice(), criteria.maxPrice(), criteria.inStock(),
                criteria.sortBy(), criteria.direction(), criteria.page(), criteria.size()));
    }

    @Operation(summary = "Search books by keyword, title, author or ISBN",
            description = "Text criteria are case-insensitive partial matches and can be combined with all list filters.")
    @GetMapping("/search")
    public PageResponse<BookResponse> searchBooks(@Valid @ParameterObject BookSearchCriteria criteria) {
        return bookService.search(criteria);
    }

    @Operation(summary = "Get book details including the tentative delivery date")
    @GetMapping("/{id}")
    public BookResponse getBook(@PathVariable UUID id) {
        return bookService.getById(id);
    }

    @Operation(summary = "Browse books of a category")
    @GetMapping("/category/{categoryId}")
    public PageResponse<BookResponse> getByCategory(@PathVariable UUID categoryId,
                                                    @Valid @ParameterObject BookBrowseCriteria criteria) {
        return bookService.browseByCategory(categoryId, criteria);
    }

    @Operation(summary = "Browse books of a publisher / brand")
    @GetMapping("/publisher/{publisherId}")
    public PageResponse<BookResponse> getByPublisher(@PathVariable UUID publisherId,
                                                     @Valid @ParameterObject BookBrowseCriteria criteria) {
        return bookService.browseByPublisher(publisherId, criteria);
    }

    @Operation(summary = "Related books",
            description = "Explicit relations first, then books by the same author, then the same category. Out-of-stock books are omitted.")
    @GetMapping("/{id}/related")
    public List<BookResponse> getRelated(@PathVariable UUID id,
                                         @Parameter(description = "Maximum number of books (1-20)")
                                         @RequestParam(defaultValue = "6") @Min(1) @Max(20) int limit) {
        return bookService.getRelatedBooks(id, limit);
    }
}
