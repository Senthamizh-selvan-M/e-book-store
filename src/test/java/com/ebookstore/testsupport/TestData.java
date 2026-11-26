package com.ebookstore.testsupport;

import com.ebookstore.config.AppProperties;
import com.ebookstore.entity.Book;
import com.ebookstore.entity.Category;
import com.ebookstore.entity.Order;
import com.ebookstore.entity.OrderItem;
import com.ebookstore.entity.Publisher;
import com.ebookstore.entity.Role;
import com.ebookstore.entity.ShippingAddress;
import com.ebookstore.entity.User;
import com.ebookstore.enums.OrderStatus;
import com.ebookstore.enums.RoleName;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Builders for unit tests (entities are plain objects with generated ids, never persisted). */
public final class TestData {

    private TestData() {
    }

    public static AppProperties props() {
        return new AppProperties(
                new AppProperties.Jwt("unit-test-secret-unit-test-secret-0123456789", 60, "ebookstore-backend"),
                new AppProperties.Cors(List.of("http://localhost:3000")),
                new AppProperties.Rewards(new BigDecimal("0.10"), 100),
                new AppProperties.Pricing(new BigDecimal("100.00"), new BigDecimal("0.05"),
                        new BigDecimal("50.00"), new BigDecimal("4.99")),
                new AppProperties.Orders(48, 20),
                new AppProperties.Seed(false, "Admin@123", "Customer@123"));
    }

    public static Category category(String name) {
        Category c = new Category();
        c.setId(UUID.randomUUID());
        c.setName(name);
        return c;
    }

    public static Publisher publisher(String name) {
        Publisher p = new Publisher();
        p.setId(UUID.randomUUID());
        p.setName(name);
        return p;
    }

    public static Book book(String title, String author, String price, int stock, Category category,
                            Publisher publisher) {
        Book b = new Book();
        b.setId(UUID.randomUUID());
        b.setTitle(title);
        b.setAuthor(author);
        b.setIsbn(String.valueOf(Math.abs(UUID.randomUUID().getMostSignificantBits())).substring(0, 10));
        b.setPrice(new BigDecimal(price));
        b.setStockQuantity(stock);
        b.setRating(new BigDecimal("4.00"));
        b.setCategory(category);
        b.setPublisher(publisher);
        b.setEstimatedDeliveryDays(3);
        return b;
    }

    public static Book book(String title, String price, int stock) {
        return book(title, "Author " + title, price, stock, category("Cat"), publisher("Pub"));
    }

    public static User user(String email, RoleName role) {
        User u = new User();
        u.setId(UUID.randomUUID());
        u.setEmail(email);
        u.setFirstName("First");
        u.setLastName("Last");
        u.setPasswordHash("hash");
        Role r = new Role(role);
        r.setId(UUID.randomUUID());
        u.getRoles().add(r);
        return u;
    }

    public static Order order(User user, OrderStatus status, Instant placedAt, Book book, int quantity) {
        Order o = new Order();
        o.setId(UUID.randomUUID());
        o.setUser(user);
        o.setOrderNumber("EBS-TEST-" + UUID.randomUUID().toString().substring(0, 6));
        o.setStatus(status);
        o.setPlacedAt(placedAt);
        o.setShippingAddress(new ShippingAddress("N", "1", "L", "C", "S", "P", "X"));
        OrderItem i = new OrderItem();
        i.setId(UUID.randomUUID());
        i.setBook(book);
        i.setTitle(book.getTitle());
        i.setAuthor(book.getAuthor());
        i.setUnitPrice(book.getPrice());
        i.setQuantity(quantity);
        i.setLineTotal(book.getPrice().multiply(BigDecimal.valueOf(quantity)));
        o.addItem(i);
        o.setSubtotal(i.getLineTotal());
        o.setTotalAmount(i.getLineTotal());
        return o;
    }
}
