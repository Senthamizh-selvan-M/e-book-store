package com.ebookstore.service;

import com.ebookstore.dto.request.BookBrowseCriteria;
import com.ebookstore.dto.request.BookSearchCriteria;
import com.ebookstore.dto.response.BookResponse;
import com.ebookstore.dto.response.PageResponse;
import java.util.List;
import java.util.UUID;

public interface BookService {

    PageResponse<BookResponse> search(BookSearchCriteria criteria);

    PageResponse<BookResponse> browseByCategory(UUID categoryId, BookBrowseCriteria criteria);

    PageResponse<BookResponse> browseByPublisher(UUID publisherId, BookBrowseCriteria criteria);

    BookResponse getById(UUID id);

    List<BookResponse> getRelatedBooks(UUID id, int limit);
}
