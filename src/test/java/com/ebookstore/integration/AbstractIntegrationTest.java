package com.ebookstore.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ebookstore.entity.Book;
import com.ebookstore.entity.Category;
import com.ebookstore.entity.Publisher;
import com.ebookstore.entity.Role;
import com.ebookstore.entity.User;
import com.ebookstore.enums.RoleName;
import com.ebookstore.repository.BookRepository;
import com.ebookstore.repository.CategoryRepository;
import com.ebookstore.repository.PublisherRepository;
import com.ebookstore.repository.RoleRepository;
import com.ebookstore.repository.UserRepository;
import com.ebookstore.service.CustomerProvisioningService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Base class for integration tests. They run against the separate PostgreSQL database
 * {@code ebookstore_test_db} (profile "test"); every test starts from an empty schema plus a small fixed catalogue.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class AbstractIntegrationTest {

    static final String PASSWORD = "Str0ngPass!";

    @Autowired protected MockMvc mockMvc;
    @Autowired protected ObjectMapper objectMapper;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected TransactionTemplate tx;
    @Autowired protected UserRepository userRepository;
    @Autowired protected RoleRepository roleRepository;
    @Autowired protected BookRepository bookRepository;
    @Autowired protected CategoryRepository categoryRepository;
    @Autowired protected PublisherRepository publisherRepository;
    @Autowired protected PasswordEncoder passwordEncoder;
    @Autowired protected CustomerProvisioningService provisioningService;

    protected Category programming;
    protected Category fiction;
    protected Publisher pearson;
    protected Publisher penguin;
    protected Book cleanCode;     // 30.00, stock 10, Programming / Pearson
    protected Book refactoring;   // 45.00, stock 5,  Programming / Pearson
    protected Book dune;          // 20.00, stock 3,  Fiction / Penguin
    protected Book soldOut;       // 15.00, stock 0,  Fiction / Penguin

    @BeforeEach
    void resetDatabase() {
        jdbc.execute("TRUNCATE TABLE gift_point_transactions, gift_point_accounts, payments, order_items, orders, "
                + "cart_items, carts, addresses, book_related, books, categories, publishers, user_roles, users, "
                + "roles RESTART IDENTITY CASCADE");
        programming = categoryRepository.save(category("Programming"));
        fiction = categoryRepository.save(category("Fiction"));
        pearson = publisherRepository.save(publisher("Pearson"));
        penguin = publisherRepository.save(publisher("Penguin"));
        cleanCode = bookRepository.save(book("Clean Code", "Robert Martin", "9780132350884", "30.00", 10,
                programming, pearson, "4.70"));
        refactoring = bookRepository.save(book("Refactoring", "Martin Fowler", "9780134757599", "45.00", 5,
                programming, pearson, "4.60"));
        dune = bookRepository.save(book("Dune", "Frank Herbert", "9780441013593", "20.00", 3, fiction, penguin,
                "4.80"));
        soldOut = bookRepository.save(book("Sold Out Novel", "Some Author", "9781111111111", "15.00", 0, fiction,
                penguin, "3.50"));
    }

    // ---- builders -------------------------------------------------------------------------------------------

    private static Category category(String name) {
        Category c = new Category();
        c.setName(name);
        return c;
    }

    private static Publisher publisher(String name) {
        Publisher p = new Publisher();
        p.setName(name);
        return p;
    }

    protected static Book book(String title, String author, String isbn, String price, int stock, Category c,
                               Publisher p, String rating) {
        Book b = new Book();
        b.setTitle(title);
        b.setAuthor(author);
        b.setIsbn(isbn);
        b.setDescription("Description of " + title);
        b.setPrice(new BigDecimal(price));
        b.setStockQuantity(stock);
        b.setRating(new BigDecimal(rating));
        b.setCategory(c);
        b.setPublisher(p);
        return b;
    }

    /** Creates an enabled user with the given role (customers also get cart and gift-point account). */
    protected User createUser(String email, RoleName roleName) {
        return tx.execute(status -> {
            Role role = roleRepository.findByName(roleName).orElseGet(() -> roleRepository.save(new Role(roleName)));
            User u = new User();
            u.setEmail(email);
            u.setFirstName("Test");
            u.setLastName("User");
            u.setPasswordHash(passwordEncoder.encode(PASSWORD));
            u.getRoles().add(role);
            userRepository.save(u);
            if (roleName == RoleName.CUSTOMER) {
                provisioningService.provision(u);
            }
            return u;
        });
    }

    // ---- HTTP helpers ---------------------------------------------------------------------------------------

    protected String loginToken(String email) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("email", email, "password", PASSWORD));
        String response = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("accessToken").asText();
    }

    /** Creates a customer and returns its JWT. */
    protected String customerToken(String email) throws Exception {
        createUser(email, RoleName.CUSTOMER);
        return loginToken(email);
    }

    protected String adminToken() throws Exception {
        createUser("admin@test.com", RoleName.ADMIN);
        return loginToken("admin@test.com");
    }

    protected MockHttpServletRequestBuilder authed(MockHttpServletRequestBuilder builder, String token) {
        return builder.header("Authorization", "Bearer " + token);
    }

    protected ResultActions getAs(String token, String url) throws Exception {
        return mockMvc.perform(authed(get(url), token));
    }

    protected ResultActions send(MockHttpServletRequestBuilder builder, String token, Object body) throws Exception {
        MockHttpServletRequestBuilder b = authed(builder, token);
        if (body != null) {
            b = b.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        return mockMvc.perform(b);
    }

    protected JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    // ---- business-flow helpers ------------------------------------------------------------------------------

    protected void addToCart(String token, Book book, int quantity) throws Exception {
        send(post("/api/v1/cart/items"), token, Map.of("bookId", book.getId().toString(), "quantity", quantity))
                .andExpect(status().isOk());
    }

    protected String createAddress(String token) throws Exception {
        Map<String, Object> body = Map.of("fullName", "Alice Johnson", "phone", "+1-555-0100",
                "addressLine", "1 Main St", "city", "Austin", "state", "TX", "postalCode", "78701",
                "country", "USA", "defaultAddress", true);
        ResultActions r = send(post("/api/v1/addresses"), token, body).andExpect(status().isCreated());
        return json(r).get("id").asText();
    }

    /** Checks out the current cart; returns the order id (status PENDING_PAYMENT). */
    protected String checkout(String token, String addressId, Integer points) throws Exception {
        Map<String, Object> body = points == null ? Map.of("addressId", addressId)
                : Map.of("addressId", addressId, "pointsToRedeem", points);
        return json(send(post("/api/v1/orders/checkout"), token, body).andExpect(status().isCreated()))
                .get("id").asText();
    }

    protected ResultActions pay(String token, String orderId, Map<String, Object> details) throws Exception {
        java.util.HashMap<String, Object> body = new java.util.HashMap<>(details);
        body.put("orderId", orderId);
        return send(post("/api/v1/payments/initiate"), token, body);
    }

    protected Map<String, Object> creditCard(String lastFour) {
        return Map.of("method", "CREDIT_CARD", "cardHolderName", "Alice", "cardLastFour", lastFour);
    }

    /** Full happy path: add cart item, checkout and pay with a card. Returns the confirmed order id. */
    protected String placeConfirmedOrder(String token, Book book, int quantity, Integer points) throws Exception {
        addToCart(token, book, quantity);
        String addressId = createAddress(token);
        String orderId = checkout(token, addressId, points);
        pay(token, orderId, creditCard("4242")).andExpect(status().isCreated());
        return orderId;
    }
}
