package com.ebookstore.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.ebookstore.dto.request.AddCartItemRequest;
import com.ebookstore.dto.request.UpdateCartItemRequest;
import com.ebookstore.dto.response.BuyAgainResponse;
import com.ebookstore.dto.response.CartResponse;
import com.ebookstore.entity.Book;
import com.ebookstore.entity.Cart;
import com.ebookstore.entity.User;
import com.ebookstore.enums.RoleName;
import com.ebookstore.exception.BadRequestException;
import com.ebookstore.exception.InsufficientStockException;
import com.ebookstore.exception.ResourceNotFoundException;
import com.ebookstore.mapper.BookMapper;
import com.ebookstore.mapper.CartMapper;
import com.ebookstore.repository.BookRepository;
import com.ebookstore.repository.CartRepository;
import com.ebookstore.repository.UserRepository;
import com.ebookstore.service.impl.CartServiceImpl;
import com.ebookstore.testsupport.TestData;
import com.ebookstore.util.PricingCalculator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CartServiceImplTest {

    @Mock CartRepository cartRepository;
    @Mock BookRepository bookRepository;
    @Mock UserRepository userRepository;

    private CartServiceImpl service;
    private User user;
    private Cart cart;
    private Book book;

    @BeforeEach
    void setUp() {
        var props = TestData.props();
        Clock clock = Clock.fixed(Instant.parse("2025-06-10T12:00:00Z"), ZoneOffset.UTC);
        CartMapper mapper = new CartMapper(new BookMapper(clock), new PricingCalculator(props));
        service = new CartServiceImpl(cartRepository, bookRepository, userRepository, mapper, props);
        user = TestData.user("a@b.com", RoleName.CUSTOMER);
        cart = new Cart();
        cart.setId(UUID.randomUUID());
        cart.setUser(user);
        book = TestData.book("Clean Code", "30.00", 5);
        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.of(cart));
        when(bookRepository.findById(book.getId())).thenReturn(Optional.of(book));
    }

    @Test
    void addItemCalculatesTotals() {
        CartResponse r = service.addItem(user.getId(), new AddCartItemRequest(book.getId(), 2));
        assertThat(r.items()).hasSize(1);
        assertThat(r.totalQuantity()).isEqualTo(2);
        assertThat(r.subtotal()).isEqualByComparingTo("60.00");
        assertThat(r.shippingFee()).isEqualByComparingTo("0.00");
        assertThat(r.total()).isEqualByComparingTo("60.00");
    }

    @Test
    void addingSameBookAccumulatesQuantity() {
        service.addItem(user.getId(), new AddCartItemRequest(book.getId(), 2));
        CartResponse r = service.addItem(user.getId(), new AddCartItemRequest(book.getId(), 1));
        assertThat(r.items()).hasSize(1);
        assertThat(r.totalQuantity()).isEqualTo(3);
    }

    @Test
    void smallCartPaysShipping() {
        Book cheap = TestData.book("Cheap", "10.00", 5);
        when(bookRepository.findById(cheap.getId())).thenReturn(Optional.of(cheap));
        CartResponse r = service.addItem(user.getId(), new AddCartItemRequest(cheap.getId(), 1));
        assertThat(r.shippingFee()).isEqualByComparingTo("4.99");
        assertThat(r.total()).isEqualByComparingTo("14.99");
    }

    @Test
    void largeCartGetsDiscount() {
        Book pricey = TestData.book("Pricey", "60.00", 5);
        when(bookRepository.findById(pricey.getId())).thenReturn(Optional.of(pricey));
        CartResponse r = service.addItem(user.getId(), new AddCartItemRequest(pricey.getId(), 2));
        assertThat(r.discountAmount()).isEqualByComparingTo("6.00");
        assertThat(r.total()).isEqualByComparingTo("114.00");
    }

    @Test
    void addMoreThanStockFails() {
        assertThatThrownBy(() -> service.addItem(user.getId(), new AddCartItemRequest(book.getId(), 6)))
                .isInstanceOf(InsufficientStockException.class).hasMessageContaining("Only 5");
    }

    @Test
    void accumulatedQuantityIsValidatedAgainstStock() {
        service.addItem(user.getId(), new AddCartItemRequest(book.getId(), 4));
        assertThatThrownBy(() -> service.addItem(user.getId(), new AddCartItemRequest(book.getId(), 2)))
                .isInstanceOf(InsufficientStockException.class);
    }

    @Test
    void outOfStockBookCannotBeAdded() {
        book.setStockQuantity(0);
        assertThatThrownBy(() -> service.addItem(user.getId(), new AddCartItemRequest(book.getId(), 1)))
                .isInstanceOf(InsufficientStockException.class).hasMessageContaining("out of stock");
    }

    @Test
    void quantityAbovePerItemMaximumFails() {
        book.setStockQuantity(100);
        assertThatThrownBy(() -> service.addItem(user.getId(), new AddCartItemRequest(book.getId(), 21)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void unknownBookIsNotFound() {
        assertThatThrownBy(() -> service.addItem(user.getId(), new AddCartItemRequest(UUID.randomUUID(), 1)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateItemChangesQuantity() {
        service.addItem(user.getId(), new AddCartItemRequest(book.getId(), 1));
        CartResponse r = service.updateItem(user.getId(), book.getId(), new UpdateCartItemRequest(4));
        assertThat(r.totalQuantity()).isEqualTo(4);
    }

    @Test
    void updateBeyondStockFailsAndMissingItemIsNotFound() {
        service.addItem(user.getId(), new AddCartItemRequest(book.getId(), 1));
        assertThatThrownBy(() -> service.updateItem(user.getId(), book.getId(), new UpdateCartItemRequest(9)))
                .isInstanceOf(InsufficientStockException.class);
        assertThatThrownBy(() -> service.updateItem(user.getId(), UUID.randomUUID(), new UpdateCartItemRequest(1)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void removeItemAndClear() {
        service.addItem(user.getId(), new AddCartItemRequest(book.getId(), 1));
        assertThat(service.removeItem(user.getId(), book.getId()).items()).isEmpty();
        assertThatThrownBy(() -> service.removeItem(user.getId(), book.getId()))
                .isInstanceOf(ResourceNotFoundException.class);

        service.addItem(user.getId(), new AddCartItemRequest(book.getId(), 1));
        CartResponse cleared = service.clear(user.getId());
        assertThat(cleared.items()).isEmpty();
        assertThat(cleared.totalQuantity()).isZero();
        assertThat(cleared.total()).isEqualByComparingTo("0.00");
    }

    @Test
    void getCartCreatesCartWhenMissing() {
        UUID newUser = UUID.randomUUID();
        User u = TestData.user("n@b.com", RoleName.CUSTOMER);
        when(cartRepository.findByUserId(newUser)).thenReturn(Optional.empty());
        when(userRepository.findById(newUser)).thenReturn(Optional.of(u));
        when(cartRepository.save(any(Cart.class))).thenAnswer(i -> i.getArgument(0));
        assertThat(service.getCart(newUser).items()).isEmpty();
    }

    @Test
    void getCartForUnknownUserFails() {
        UUID newUser = UUID.randomUUID();
        when(cartRepository.findByUserId(newUser)).thenReturn(Optional.empty());
        when(userRepository.findById(newUser)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getCart(newUser)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void addAvailableBooksSkipsUnavailableAndCapsQuantity() {
        Book soldOut = TestData.book("Sold out", "20.00", 0);
        Book scarce = TestData.book("Scarce", "20.00", 2);
        UUID missing = UUID.randomUUID();
        when(bookRepository.findAllById(any())).thenReturn(List.of(book, soldOut, scarce));

        Map<UUID, Integer> wanted = new java.util.LinkedHashMap<>();
        wanted.put(book.getId(), 1);
        wanted.put(soldOut.getId(), 1);
        wanted.put(scarce.getId(), 5);
        wanted.put(missing, 1);
        BuyAgainResponse r = service.addAvailableBooks(user.getId(), wanted);

        assertThat(r.addedBookIds()).containsExactlyInAnyOrder(book.getId(), scarce.getId());
        assertThat(r.skipped()).hasSize(2);
        assertThat(r.cart().totalQuantity()).isEqualTo(3); // 1 + capped at 2

        // second call: everything is already at its maximum
        BuyAgainResponse again = service.addAvailableBooks(user.getId(), Map.of(scarce.getId(), 3));
        assertThat(again.addedBookIds()).isEmpty();
        assertThat(again.skipped().get(0).reason()).contains("Maximum");
    }
}
