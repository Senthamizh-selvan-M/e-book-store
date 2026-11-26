package com.ebookstore.service.impl;

import com.ebookstore.dto.request.BookBrowseCriteria;
import com.ebookstore.dto.request.BookSearchCriteria;
import com.ebookstore.dto.response.BookResponse;
import com.ebookstore.dto.response.PageResponse;
import com.ebookstore.entity.Book;
import com.ebookstore.exception.BadRequestException;
import com.ebookstore.exception.ResourceNotFoundException;
import com.ebookstore.mapper.BookMapper;
import com.ebookstore.repository.BookRepository;
import com.ebookstore.repository.BookSpecifications;
import com.ebookstore.repository.CategoryRepository;
import com.ebookstore.repository.PublisherRepository;
import com.ebookstore.service.BookService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class BookServiceImpl implements BookService {

    private final BookRepository bookRepository;
    private final CategoryRepository categoryRepository;
    private final PublisherRepository publisherRepository;
    private final BookMapper bookMapper;

    public BookServiceImpl(BookRepository bookRepository, CategoryRepository categoryRepository,
                           PublisherRepository publisherRepository, BookMapper bookMapper) {
        this.bookRepository = bookRepository;
        this.categoryRepository = categoryRepository;
        this.publisherRepository = publisherRepository;
        this.bookMapper = bookMapper;
    }

    @Override
    public PageResponse<BookResponse> search(BookSearchCriteria c) {
        if (c.minPrice() != null && c.maxPrice() != null && c.minPrice().compareTo(c.maxPrice()) > 0) {
            throw new BadRequestException("minPrice must not be greater than maxPrice");
        }
        var spec = BookSpecifications.filter(c.keyword(), c.title(), c.author(), c.isbn(), c.categoryId(),
                c.publisherId(), c.minPrice(), c.maxPrice(), c.inStock());
        return PageResponse.of(bookRepository.findAll(spec, pageable(c)).map(bookMapper::toResponse));
    }

    @Override
    public PageResponse<BookResponse> browseByCategory(UUID categoryId, BookBrowseCriteria criteria) {
        if (!categoryRepository.existsById(categoryId)) {
            throw new ResourceNotFoundException("Category not found");
        }
        return search(criteria.toSearchCriteria().withCategory(categoryId));
    }

    @Override
    public PageResponse<BookResponse> browseByPublisher(UUID publisherId, BookBrowseCriteria criteria) {
        if (!publisherRepository.existsById(publisherId)) {
            throw new ResourceNotFoundException("Publisher not found");
        }
        return search(criteria.toSearchCriteria().withPublisher(publisherId));
    }

    @Override
    public BookResponse getById(UUID id) {
        return bookMapper.toResponse(find(id));
    }

    /**
     * Related books: explicit relations first, then same author, then same category (best rated first),
     * de-duplicated and limited. Out-of-stock books are not suggested.
     */
    @Override
    public List<BookResponse> getRelatedBooks(UUID id, int limit) {
        if (limit < 1 || limit > 20) {
            throw new BadRequestException("limit must be between 1 and 20");
        }
        Book book = find(id);
        Map<UUID, Book> related = new LinkedHashMap<>();
        book.getRelatedBooks().stream().filter(b -> b.getStockQuantity() > 0).forEach(b -> related.put(b.getId(), b));
        Pageable top = PageRequest.of(0, limit);
        bookRepository.findSameAuthorInStock(id, book.getAuthor(), top).forEach(b -> related.putIfAbsent(b.getId(), b));
        bookRepository.findSameCategoryInStock(id, book.getCategory().getId(), top)
                .forEach(b -> related.putIfAbsent(b.getId(), b));
        List<Book> result = new ArrayList<>(related.values());
        return result.stream().limit(limit).map(bookMapper::toResponse).toList();
    }

    private Book find(UUID id) {
        return bookRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Book not found"));
    }

    private Pageable pageable(BookSearchCriteria c) {
        Sort.Direction dir = "desc".equalsIgnoreCase(c.direction()) ? Sort.Direction.DESC : Sort.Direction.ASC;
        Sort sort = switch (c.sortBy().toLowerCase()) {
            case "price" -> Sort.by(dir, "price");
            case "rating" -> Sort.by(dir, "rating").and(Sort.by(Sort.Direction.DESC, "ratingCount"));
            case "popularity" -> Sort.by(dir, "soldCount");
            default -> Sort.by(dir, "title");
        };
        return PageRequest.of(c.page(), c.size(), sort.and(Sort.by("id")));
    }
}
