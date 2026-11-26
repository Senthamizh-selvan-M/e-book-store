package com.ebookstore.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ebookstore.entity.Book;
import com.ebookstore.entity.Cart;
import com.ebookstore.entity.CartItem;
import com.ebookstore.entity.GiftPointAccount;
import com.ebookstore.entity.Order;
import com.ebookstore.entity.OrderItem;
import com.ebookstore.entity.Payment;
import com.ebookstore.entity.ShippingAddress;
import com.ebookstore.entity.User;
import com.ebookstore.enums.OrderStatus;
import com.ebookstore.enums.PaymentMethod;
import com.ebookstore.enums.PaymentStatus;
import com.ebookstore.enums.RoleName;
import com.ebookstore.exception.InsufficientStockException;
import com.ebookstore.repository.AddressRepository;
import com.ebookstore.repository.CartRepository;
import com.ebookstore.repository.GiftPointAccountRepository;
import com.ebookstore.repository.OrderItemRepository;
import com.ebookstore.repository.OrderRepository;
import com.ebookstore.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.MediaType;

/** Persistence, repository queries, constraints and transaction behaviour against the PostgreSQL test database. */
class DatabaseIntegrityIntegrationTest extends AbstractIntegrationTest {

    @Autowired OrderRepository orderRepository;
    @Autowired OrderItemRepository orderItemRepository;
    @Autowired PaymentRepository paymentRepository;
    @Autowired CartRepository cartRepository;
    @Autowired AddressRepository addressRepository;
    @Autowired GiftPointAccountRepository accountRepository;

    private Order newOrder(User user, String number, OrderStatus status, Instant placedAt, Book book, int qty) {
        Order o = new Order();
        o.setUser(user);
        o.setOrderNumber(number);
        o.setStatus(status);
        o.setPlacedAt(placedAt);
        o.setShippingAddress(new ShippingAddress("N", "1", "L", "C", "S", "P", "X"));
        OrderItem i = new OrderItem();
        i.setBook(book);
        i.setTitle(book.getTitle());
        i.setAuthor(book.getAuthor());
        i.setUnitPrice(book.getPrice());
        i.setQuantity(qty);
        i.setLineTotal(book.getPrice().multiply(BigDecimal.valueOf(qty)));
        o.addItem(i);
        o.setSubtotal(i.getLineTotal());
        o.setTotalAmount(i.getLineTotal());
        return orderRepository.saveAndFlush(o);
    }

    // ---- entity persistence ---------------------------------------------------------------------------------

    @Test
    void entitiesArePersistedWithRelationshipsAndTimestamps() {
        User user = createUser("a@test.com", RoleName.CUSTOMER);
        Order order = tx.execute(s -> newOrder(userRepository.findById(user.getId()).orElseThrow(), "EBS-1",
                OrderStatus.CONFIRMED, Instant.now(), bookRepository.findById(cleanCode.getId()).orElseThrow(), 2));

        tx.executeWithoutResult(s -> {
            Order loaded = orderRepository.findById(order.getId()).orElseThrow();
            assertThat(loaded.getItems()).hasSize(1);
            assertThat(loaded.getItems().get(0).getBook().getTitle()).isEqualTo("Clean Code");
            assertThat(loaded.getUser().getEmail()).isEqualTo("a@test.com");
            assertThat(loaded.getShippingAddress().getCity()).isEqualTo("C");
            assertThat(loaded.getCreatedAt()).isNotNull();
            assertThat(loaded.getUpdatedAt()).isNotNull();
            assertThat(loaded.getId()).isNotNull();
        });
        tx.executeWithoutResult(s -> {
            User loaded = userRepository.findById(user.getId()).orElseThrow();
            assertThat(loaded.getRoles()).extracting(r -> r.getName()).containsExactly(RoleName.CUSTOMER);
            assertThat(cartRepository.findByUserId(user.getId())).isPresent();
            assertThat(accountRepository.findByUserId(user.getId())).get()
                    .extracting(GiftPointAccount::getBalance).isEqualTo(100);
        });
    }

    @Test
    void paymentIsOneToOneWithOrder() {
        User user = createUser("a@test.com", RoleName.CUSTOMER);
        Order order = tx.execute(s -> newOrder(userRepository.findById(user.getId()).orElseThrow(), "EBS-1",
                OrderStatus.CONFIRMED, Instant.now(), bookRepository.findById(cleanCode.getId()).orElseThrow(), 1));
        Payment payment = tx.execute(s -> paymentRepository.save(payment(orderRepository.getReferenceById(order.getId()),
                "TXN-1")));

        assertThat(paymentRepository.findByOrderId(order.getId())).get().extracting(Payment::getId)
                .isEqualTo(payment.getId());
        assertThat(paymentRepository.findByIdAndUserId(payment.getId(), user.getId())).isPresent();
        assertThat(paymentRepository.findByIdAndUserId(payment.getId(), java.util.UUID.randomUUID())).isEmpty();
        assertThat(paymentRepository.existsByOrderId(order.getId())).isTrue();
        assertThat(paymentRepository.existsByTransactionReference("TXN-1")).isTrue();
    }

    private Payment payment(Order order, String reference) {
        Payment p = new Payment();
        p.setOrder(order);
        p.setTransactionReference(reference);
        p.setMethod(PaymentMethod.UPI);
        p.setStatus(PaymentStatus.SUCCESS);
        p.setAmount(new BigDecimal("10.00"));
        return p;
    }

    // ---- repository queries ---------------------------------------------------------------------------------

    @Test
    void bookSpecificationsFilterCombinedCriteria() {
        var spec = com.ebookstore.repository.BookSpecifications.filter("martin", null, null, null,
                programming.getId(), pearson.getId(), new BigDecimal("10"), new BigDecimal("40"), true);
        List<Book> result = bookRepository.findAll(spec);
        assertThat(result).extracting(Book::getTitle).containsExactly("Clean Code");

        assertThat(bookRepository.findAll(com.ebookstore.repository.BookSpecifications.filter(null, null, null, null,
                null, null, null, null, null))).hasSize(4);
        assertThat(bookRepository.findAll((Specification<Book>) com.ebookstore.repository.BookSpecifications
                .filter("%", null, null, null, null, null, null, null, null))).isEmpty(); // wildcard is escaped
    }

    @Test
    void relatedBookQueriesExcludeSelfAndOutOfStock() {
        assertThat(bookRepository.findSameCategoryInStock(cleanCode.getId(), programming.getId(), PageRequest.of(0, 10)))
                .extracting(Book::getTitle).containsExactly("Refactoring");
        assertThat(bookRepository.findSameCategoryInStock(dune.getId(), fiction.getId(), PageRequest.of(0, 10)))
                .isEmpty(); // the only other fiction book is out of stock
        assertThat(bookRepository.findSameAuthorInStock(cleanCode.getId(), "Robert Martin", PageRequest.of(0, 10)))
                .isEmpty();
    }

    @Test
    void purchaseHistoryQueriesOnlyCountPurchasedOrders() {
        User user = createUser("a@test.com", RoleName.CUSTOMER);
        tx.executeWithoutResult(s -> {
            User u = userRepository.findById(user.getId()).orElseThrow();
            Book c = bookRepository.findById(cleanCode.getId()).orElseThrow();
            Book d = bookRepository.findById(dune.getId()).orElseThrow();
            newOrder(u, "EBS-1", OrderStatus.DELIVERED, Instant.now().minusSeconds(1000), c, 2);
            newOrder(u, "EBS-2", OrderStatus.CONFIRMED, Instant.now().minusSeconds(500), c, 1);
            newOrder(u, "EBS-3", OrderStatus.CANCELLED, Instant.now(), d, 5);
        });

        var stats = orderItemRepository.findPurchasedBookStats(user.getId(), OrderStatus.PURCHASED);
        assertThat(stats).hasSize(1);
        assertThat(stats.get(0).bookId()).isEqualTo(cleanCode.getId());
        assertThat(stats.get(0).timesPurchased()).isEqualTo(3);
        assertThat(orderItemRepository.findPurchasedItemsWithBooks(user.getId(), OrderStatus.PURCHASED)).hasSize(2);
        assertThat(orderRepository.countByUserId(user.getId())).isEqualTo(3);
        assertThat(orderRepository.findByUserId(user.getId(), PageRequest.of(0, 2)).getTotalElements()).isEqualTo(3);
        assertThat(orderRepository.findByUserIdAndStatusIn(user.getId(), Set.of(OrderStatus.CANCELLED))).hasSize(1);
        assertThat(orderRepository.existsByOrderNumber("EBS-1")).isTrue();
        assertThat(orderRepository.existsByOrderNumber("EBS-9")).isFalse();
    }

    @Test
    void recommendationCandidateQueryExcludesGivenBooksAndOutOfStock() {
        List<Book> candidates = bookRepository.findRecommendationCandidates(Set.of(cleanCode.getId()),
                Set.of(programming.getId(), fiction.getId()), Set.of("x"), Set.of(pearson.getId()));
        assertThat(candidates).extracting(Book::getTitle).containsExactlyInAnyOrder("Refactoring", "Dune");
    }

    @Test
    void lockingQueryReturnsBooksInStableOrder() {
        tx.executeWithoutResult(s -> {
            List<Book> locked = bookRepository.findAllByIdForUpdate(
                    List.of(dune.getId(), cleanCode.getId(), refactoring.getId()));
            List<java.util.UUID> expected = jdbc.queryForList("select id from books where id in (?, ?, ?) order by id", java.util.UUID.class, dune.getId(), cleanCode.getId(), refactoring.getId());
            assertThat(locked).extracting(Book::getId).containsExactlyElementsOf(expected);
        });
    }

    // ---- constraints ----------------------------------------------------------------------------------------

    @Test
    void duplicateEmailAndIsbnAreRejectedByUniqueConstraints() {
        createUser("dup@test.com", RoleName.CUSTOMER);
        assertThatThrownBy(() -> createUser("dup@test.com", RoleName.CUSTOMER))
                .isInstanceOf(DataIntegrityViolationException.class);

        Book clone = book("Other", "Other", cleanCode.getIsbn(), "1.00", 1, programming, pearson, "3.00");
        assertThatThrownBy(() -> bookRepository.saveAndFlush(clone)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void negativeStockAndPriceAreRejectedByCheckConstraints() {
        assertThatThrownBy(() -> jdbc.update("update books set stock_quantity = -1 where id = ?", cleanCode.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("update books set price = -1 where id = ?", cleanCode.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void giftPointBalanceCannotGoNegative() {
        createUser("a@test.com", RoleName.CUSTOMER);
        assertThatThrownBy(() -> jdbc.update("update gift_point_accounts set balance = -1"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void cartItemRequiresPositiveQuantityAndUniqueBookPerCart() {
        User user = createUser("a@test.com", RoleName.CUSTOMER);
        Cart cart = cartRepository.findByUserId(user.getId()).orElseThrow();
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
            Cart c = cartRepository.findByUserId(user.getId()).orElseThrow();
            CartItem item = new CartItem();
            item.setBook(bookRepository.getReferenceById(cleanCode.getId()));
            item.setQuantity(0);
            c.addItem(item);
        })).isInstanceOf(DataIntegrityViolationException.class);

        tx.executeWithoutResult(s -> {
            Cart c = cartRepository.findByUserId(user.getId()).orElseThrow();
            CartItem item = new CartItem();
            item.setBook(bookRepository.getReferenceById(cleanCode.getId()));
            item.setQuantity(1);
            c.addItem(item);
        });
        assertThatThrownBy(() -> jdbc.update("insert into cart_items(id, cart_id, book_id, quantity, created_at, "
                + "updated_at) select gen_random_uuid(), cart_id, book_id, 1, now(), now() from cart_items"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(cart.getId()).isNotNull();
    }

    @Test
    void foreignKeysPreventOrphansAndGuardReferencedRows() {
        User user = createUser("a@test.com", RoleName.CUSTOMER);
        tx.executeWithoutResult(s -> newOrder(userRepository.findById(user.getId()).orElseThrow(), "EBS-1",
                OrderStatus.CONFIRMED, Instant.now(), bookRepository.findById(cleanCode.getId()).orElseThrow(), 1));

        // a book that is referenced by an order item cannot be deleted
        assertThatThrownBy(() -> jdbc.update("delete from books where id = ?", cleanCode.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        // a category with books cannot be deleted
        assertThatThrownBy(() -> jdbc.update("delete from categories where id = ?", programming.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        // a user with orders cannot be deleted
        assertThatThrownBy(() -> jdbc.update("delete from users where id = ?", user.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        // an address cannot reference a user that does not exist
        assertThatThrownBy(() -> jdbc.update("insert into addresses(id, user_id, full_name, phone, address_line, city, "
                + "state, postal_code, country, default_address, created_at, updated_at) values (gen_random_uuid(), "
                + "gen_random_uuid(), 'a','b','c','d','e','f','g', false, now(), now())"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void orderRequiresAnExistingUserAndUniqueOrderNumber() {
        User user = createUser("a@test.com", RoleName.CUSTOMER);
        tx.executeWithoutResult(s -> newOrder(userRepository.findById(user.getId()).orElseThrow(), "EBS-1",
                OrderStatus.CONFIRMED, Instant.now(), bookRepository.findById(cleanCode.getId()).orElseThrow(), 1));
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> newOrder(
                userRepository.findById(user.getId()).orElseThrow(), "EBS-1", OrderStatus.CONFIRMED, Instant.now(),
                bookRepository.findById(dune.getId()).orElseThrow(), 1))).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void secondPaymentForSameOrderViolatesUniqueConstraint() {
        User user = createUser("a@test.com", RoleName.CUSTOMER);
        Order order = tx.execute(s -> newOrder(userRepository.findById(user.getId()).orElseThrow(), "EBS-1",
                OrderStatus.CONFIRMED, Instant.now(), bookRepository.findById(cleanCode.getId()).orElseThrow(), 1));
        tx.executeWithoutResult(s -> paymentRepository.save(payment(orderRepository.getReferenceById(order.getId()), "T1")));
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> paymentRepository.saveAndFlush(
                payment(orderRepository.getReferenceById(order.getId()), "T2"))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletingAddressDoesNotAffectHistoricOrders() throws Exception {
        String token = customerToken("a@test.com");
        String orderId = placeConfirmedOrder(token, cleanCode, 1, null);
        jdbc.update("delete from addresses");
        getAs(token, "/api/v1/orders/" + orderId)
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                        "$.shippingAddress.city").value("Austin"));
        assertThat(addressRepository.count()).isZero();
    }

    // ---- transactions / data integrity ----------------------------------------------------------------------

    @Test
    void failedCheckoutRollsBackEverything() throws Exception {
        String token = customerToken("a@test.com");
        String address = createAddress(token);
        addToCart(token, cleanCode, 2);
        addToCart(token, dune, 3);
        jdbc.update("update books set stock_quantity = 1 where id = ?", dune.getId()); // second item cannot be fulfilled

        send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/orders/checkout"),
                token, java.util.Map.of("addressId", address))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isConflict());

        // the first item's stock reservation was rolled back together with the order
        assertThat(jdbc.queryForObject("select stock_quantity from books where id = ?", Integer.class,
                cleanCode.getId())).isEqualTo(10);
        assertThat(jdbc.queryForObject("select count(*) from orders", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from order_items", Integer.class)).isZero();
    }

    @Test
    void transactionRollbackLeavesNoPartialData() {
        int before = (int) bookRepository.count();
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
            bookRepository.save(book("Temp", "T", "9780000000001", "1.00", 1, programming, pearson, "3.00"));
            throw new InsufficientStockException("boom");
        })).isInstanceOf(InsufficientStockException.class);
        assertThat(bookRepository.count()).isEqualTo(before);
        assertThat(bookRepository.findByIsbn("9780000000001")).isEmpty();
    }

    @Test
    void stockAndRewardBookkeepingStaysConsistentAcrossPurchaseAndCancel() throws Exception {
        String token = customerToken("a@test.com");
        String orderId = placeConfirmedOrder(token, cleanCode, 3, 30);

        int stock = jdbc.queryForObject("select stock_quantity from books where id = ?", Integer.class,
                cleanCode.getId());
        int sold = jdbc.queryForObject("select sold_count from books where id = ?", Integer.class, cleanCode.getId());
        assertThat(stock + sold).isEqualTo(10);

        send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post("/api/v1/orders/" + orderId + "/cancel"), token, null)
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());

        assertThat(jdbc.queryForObject("select stock_quantity from books where id = ?", Integer.class,
                cleanCode.getId())).isEqualTo(10);
        // account balance equals the sum of all signed transactions
        assertThat(jdbc.queryForObject("select balance from gift_point_accounts", Integer.class))
                .isEqualTo(jdbc.queryForObject("select sum(points) from gift_point_transactions", Integer.class));
        assertThat(jdbc.queryForObject("select count(*) from gift_point_transactions where type = 'RESTORE'",
                Integer.class)).isEqualTo(1);
    }

    @Test
    void bookRepositoryJsonSerialisationHasNoCycles() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/books/" + cleanCode.getId()).accept(MediaType.APPLICATION_JSON))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.category")
                        .doesNotExist());
    }
}
