package com.ebookstore.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.ebookstore.dto.request.BookBrowseCriteria;
import com.ebookstore.dto.request.BookSearchCriteria;
import com.ebookstore.dto.request.UpdateProfileRequest;
import com.ebookstore.dto.response.BookResponse;
import com.ebookstore.dto.response.PageResponse;
import com.ebookstore.entity.Book;
import com.ebookstore.entity.Category;
import com.ebookstore.entity.Publisher;
import com.ebookstore.entity.User;
import com.ebookstore.enums.RoleName;
import com.ebookstore.exception.BadRequestException;
import com.ebookstore.exception.ResourceNotFoundException;
import com.ebookstore.mapper.BookMapper;
import com.ebookstore.mapper.CatalogMapper;
import com.ebookstore.mapper.UserMapper;
import com.ebookstore.repository.BookRepository;
import com.ebookstore.repository.CategoryRepository;
import com.ebookstore.repository.PublisherRepository;
import com.ebookstore.repository.UserRepository;
import com.ebookstore.service.impl.BookServiceImpl;
import com.ebookstore.service.impl.CategoryServiceImpl;
import com.ebookstore.service.impl.PublisherServiceImpl;
import com.ebookstore.service.impl.UserServiceImpl;
import com.ebookstore.testsupport.TestData;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CatalogServicesTest {

    @Mock BookRepository bookRepository;
    @Mock CategoryRepository categoryRepository;
    @Mock PublisherRepository publisherRepository;
    @Mock UserRepository userRepository;

    private BookServiceImpl bookService;
    private Category category;
    private Publisher publisher;
    private Book book;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2025-06-10T12:00:00Z"), ZoneOffset.UTC);
        bookService = new BookServiceImpl(bookRepository, categoryRepository, publisherRepository,
                new BookMapper(clock));
        category = TestData.category("Programming");
        publisher = TestData.publisher("Pearson");
        book = TestData.book("Clean Code", "Robert Martin", "30.00", 5, category, publisher);
        when(bookRepository.findById(book.getId())).thenReturn(Optional.of(book));
        when(bookRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(i -> new PageImpl<>(List.of(book), i.getArgument(1), 1));
    }

    private BookSearchCriteria criteria(String sortBy, String direction, BigDecimal min, BigDecimal max) {
        return new BookSearchCriteria("clean", null, null, null, null, null, min, max, true, sortBy, direction,
                null, null);
    }

    @Test
    void searchReturnsPagedBooks() {
        PageResponse<BookResponse> page = bookService.search(criteria(null, null, null, null));
        assertThat(page.content()).hasSize(1);
        assertThat(page.content().get(0).title()).isEqualTo("Clean Code");
        assertThat(page.size()).isEqualTo(12);
        assertThat(page.page()).isZero();
    }

    @Test
    void searchSortsByRequestedField() {
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        for (String field : List.of("price", "rating", "popularity", "title")) {
            bookService.search(criteria(field, "desc", null, null));
        }
        org.mockito.Mockito.verify(bookRepository, org.mockito.Mockito.times(4))
                .findAll(any(Specification.class), captor.capture());
        List<Pageable> pageables = captor.getAllValues();
        assertThat(pageables.get(0).getSort().getOrderFor("price").isDescending()).isTrue();
        assertThat(pageables.get(1).getSort().getOrderFor("rating")).isNotNull();
        assertThat(pageables.get(2).getSort().getOrderFor("soldCount")).isNotNull();
        assertThat(pageables.get(3).getSort().getOrderFor("title")).isNotNull();
    }

    @Test
    void invalidPriceRangeIsRejected() {
        assertThatThrownBy(() -> bookService.search(criteria(null, null, new BigDecimal("50"), new BigDecimal("10"))))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void browseByCategoryAndPublisher() {
        when(categoryRepository.existsById(category.getId())).thenReturn(true);
        when(publisherRepository.existsById(publisher.getId())).thenReturn(true);
        var browse = new BookBrowseCriteria(null, null, null, null, null, null, null);

        assertThat(bookService.browseByCategory(category.getId(), browse).content()).hasSize(1);
        assertThat(bookService.browseByPublisher(publisher.getId(), browse).content()).hasSize(1);
    }

    @Test
    void browseUnknownCategoryOrPublisherIsNotFound() {
        var browse = new BookBrowseCriteria(null, null, null, null, null, null, null);
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> bookService.browseByCategory(id, browse))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> bookService.browseByPublisher(id, browse))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getByIdReturnsBookWithDeliveryDate() {
        BookResponse r = bookService.getById(book.getId());
        assertThat(r.isbn()).isEqualTo(book.getIsbn());
        assertThat(r.estimatedDeliveryDate()).isEqualTo(java.time.LocalDate.of(2025, 6, 13));
    }

    @Test
    void getByIdUnknownIsNotFound() {
        assertThatThrownBy(() -> bookService.getById(UUID.randomUUID()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void relatedBooksPreferExplicitThenAuthorThenCategoryWithoutDuplicates() {
        Book explicit = TestData.book("Explicit", "X", "10.00", 3, category, publisher);
        Book outOfStock = TestData.book("Gone", "X", "10.00", 0, category, publisher);
        Book sameAuthor = TestData.book("Same Author", "Robert Martin", "10.00", 3, category, publisher);
        Book sameCategory = TestData.book("Same Category", "Y", "10.00", 3, category, publisher);
        book.setRelatedBooks(new java.util.LinkedHashSet<>(List.of(explicit, outOfStock)));
        when(bookRepository.findSameAuthorInStock(any(), any(), any())).thenReturn(List.of(sameAuthor, explicit));
        when(bookRepository.findSameCategoryInStock(any(), any(), any())).thenReturn(List.of(sameCategory, sameAuthor));

        List<BookResponse> related = bookService.getRelatedBooks(book.getId(), 10);

        assertThat(related).extracting(BookResponse::title)
                .containsExactly("Explicit", "Same Author", "Same Category");
        assertThat(bookService.getRelatedBooks(book.getId(), 2)).hasSize(2);
    }

    @Test
    void relatedBooksLimitIsValidated() {
        assertThatThrownBy(() -> bookService.getRelatedBooks(book.getId(), 0))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> bookService.getRelatedBooks(book.getId(), 21))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void categoryAndPublisherLookups() {
        CatalogMapper mapper = new CatalogMapper();
        var categories = new CategoryServiceImpl(categoryRepository, mapper);
        var publishers = new PublisherServiceImpl(publisherRepository, mapper);
        when(categoryRepository.findAllByOrderByNameAsc()).thenReturn(List.of(category));
        when(categoryRepository.findById(category.getId())).thenReturn(Optional.of(category));
        when(publisherRepository.findAllByOrderByNameAsc()).thenReturn(List.of(publisher));
        when(publisherRepository.findById(publisher.getId())).thenReturn(Optional.of(publisher));

        assertThat(categories.getAll()).extracting("name").containsExactly("Programming");
        assertThat(categories.getById(category.getId()).name()).isEqualTo("Programming");
        assertThat(publishers.getAll()).extracting("name").containsExactly("Pearson");
        assertThat(publishers.getById(publisher.getId()).name()).isEqualTo("Pearson");
        assertThatThrownBy(() -> categories.getById(UUID.randomUUID()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> publishers.getById(UUID.randomUUID()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void userProfileReadAndUpdate() {
        var users = new UserServiceImpl(userRepository, new UserMapper());
        User user = TestData.user("a@b.com", RoleName.CUSTOMER);
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        assertThat(users.getProfile(user.getId()).email()).isEqualTo("a@b.com");
        var updated = users.updateProfile(user.getId(), new UpdateProfileRequest("  Ann ", " Lee ", "555"));
        assertThat(updated.firstName()).isEqualTo("Ann");
        assertThat(updated.lastName()).isEqualTo("Lee");
        assertThat(updated.phone()).isEqualTo("555");
        assertThatThrownBy(() -> users.getProfile(UUID.randomUUID())).isInstanceOf(ResourceNotFoundException.class);
        assertThat(Set.of(Page.empty())).hasSize(1);
    }
}
