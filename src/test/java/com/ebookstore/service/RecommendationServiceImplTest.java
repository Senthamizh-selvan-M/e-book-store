package com.ebookstore.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.ebookstore.dto.response.RecommendationResponse;
import com.ebookstore.entity.Book;
import com.ebookstore.entity.Cart;
import com.ebookstore.entity.CartItem;
import com.ebookstore.entity.Category;
import com.ebookstore.entity.OrderItem;
import com.ebookstore.entity.Publisher;
import com.ebookstore.entity.User;
import com.ebookstore.enums.OrderStatus;
import com.ebookstore.enums.RoleName;
import com.ebookstore.mapper.BookMapper;
import com.ebookstore.repository.BookRepository;
import com.ebookstore.repository.CartRepository;
import com.ebookstore.repository.OrderItemRepository;
import com.ebookstore.service.impl.RecommendationServiceImpl;
import com.ebookstore.testsupport.TestData;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageImpl;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RecommendationServiceImplTest {

    @Mock OrderItemRepository orderItemRepository;
    @Mock BookRepository bookRepository;
    @Mock CartRepository cartRepository;

    private RecommendationServiceImpl service;
    private User user;
    private Category programming;
    private Category fiction;
    private Publisher pearson;
    private Publisher penguin;
    private Book purchased;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2025-06-10T12:00:00Z"), ZoneOffset.UTC);
        service = new RecommendationServiceImpl(orderItemRepository, bookRepository, cartRepository,
                new BookMapper(clock));
        user = TestData.user("a@b.com", RoleName.CUSTOMER);
        programming = TestData.category("Programming");
        fiction = TestData.category("Fiction");
        pearson = TestData.publisher("Pearson");
        penguin = TestData.publisher("Penguin");
        purchased = TestData.book("Clean Code", "Robert Martin", "30.00", 5, programming, pearson);
        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
    }

    private OrderItem item(Book b, int qty) {
        OrderItem i = new OrderItem();
        i.setBook(b);
        i.setQuantity(qty);
        return i;
    }

    @Test
    void authorMatchOutranksCategoryAndPublisherMatches() {
        Book sameAuthor = TestData.book("Clean Architecture", "Robert Martin", "30.00", 5, fiction, penguin);
        Book sameCategory = TestData.book("Refactoring", "Fowler", "30.00", 5, programming, penguin);
        Book samePublisher = TestData.book("Other", "Someone", "30.00", 5, fiction, pearson);
        when(orderItemRepository.findPurchasedItemsWithBooks(user.getId(), OrderStatus.PURCHASED))
                .thenReturn(List.of(item(purchased, 2)));
        when(bookRepository.findRecommendationCandidates(any(), any(), any(), any()))
                .thenReturn(List.of(samePublisher, sameCategory, sameAuthor));

        List<RecommendationResponse> result = service.getRecommendations(user.getId(), 10);

        assertThat(result).extracting(r -> r.book().title())
                .containsExactly("Clean Architecture", "Refactoring", "Other");
        assertThat(result.get(0).reasons()).anyMatch(s -> s.contains("Robert Martin"));
        assertThat(result.get(1).reasons()).anyMatch(s -> s.contains("Programming"));
        assertThat(result.get(2).reasons()).anyMatch(s -> s.contains("Pearson"));
        assertThat(result.get(0).score()).isGreaterThan(result.get(1).score());
    }

    @Test
    void limitIsApplied() {
        Book a = TestData.book("A", "Robert Martin", "10.00", 5, programming, pearson);
        Book b = TestData.book("B", "Robert Martin", "10.00", 5, programming, pearson);
        when(orderItemRepository.findPurchasedItemsWithBooks(any(), any())).thenReturn(List.of(item(purchased, 1)));
        when(bookRepository.findRecommendationCandidates(any(), any(), any(), any())).thenReturn(List.of(a, b));
        assertThat(service.getRecommendations(user.getId(), 1)).hasSize(1);
    }

    @Test
    void cartBooksAndPurchasedBooksAreExcludedFromCandidateQuery() {
        Book inCart = TestData.book("In cart", "Z", "10.00", 5, programming, pearson);
        Cart cart = new Cart();
        CartItem ci = new CartItem();
        ci.setBook(inCart);
        cart.getItems().add(ci);
        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.of(cart));
        when(orderItemRepository.findPurchasedItemsWithBooks(any(), any())).thenReturn(List.of(item(purchased, 1)));
        when(bookRepository.findRecommendationCandidates(any(), any(), any(), any())).thenAnswer(i -> {
            java.util.Collection<Object> excluded = i.getArgument(0);
            assertThat(excluded).contains(inCart.getId(), purchased.getId());
            return List.of();
        });
        assertThat(service.getRecommendations(user.getId(), 5)).isEmpty();
    }

    @Test
    void withoutHistoryPopularInStockBooksAreSuggested() {
        Book popular = TestData.book("Popular", "A", "10.00", 5, programming, pearson);
        Book soldOut = TestData.book("Sold out", "B", "10.00", 0, programming, pearson);
        when(orderItemRepository.findPurchasedItemsWithBooks(any(), any())).thenReturn(List.of());
        when(bookRepository.findAll(any(Pageable.class)))
                .thenAnswer(i -> new PageImpl<>(List.of(soldOut, popular), i.getArgument(0), 2));

        List<RecommendationResponse> result = service.getRecommendations(user.getId(), 5);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).book().title()).isEqualTo("Popular");
        assertThat(result.get(0).reasons()).containsExactly("Popular with other readers");
    }
}
