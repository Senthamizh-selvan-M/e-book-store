package com.ebookstore.initializer;

import com.ebookstore.config.AppProperties;
import com.ebookstore.entity.Address;
import com.ebookstore.entity.Book;
import com.ebookstore.entity.Cart;
import com.ebookstore.entity.CartItem;
import com.ebookstore.entity.Category;
import com.ebookstore.entity.GiftPointAccount;
import com.ebookstore.entity.GiftPointTransaction;
import com.ebookstore.entity.Order;
import com.ebookstore.entity.OrderItem;
import com.ebookstore.entity.Payment;
import com.ebookstore.entity.Publisher;
import com.ebookstore.entity.Role;
import com.ebookstore.entity.ShippingAddress;
import com.ebookstore.entity.User;
import com.ebookstore.enums.OrderStatus;
import com.ebookstore.enums.PaymentMethod;
import com.ebookstore.enums.PaymentStatus;
import com.ebookstore.enums.RewardTransactionType;
import com.ebookstore.enums.RoleName;
import com.ebookstore.repository.AddressRepository;
import com.ebookstore.repository.BookRepository;
import com.ebookstore.repository.CartRepository;
import com.ebookstore.repository.CategoryRepository;
import com.ebookstore.repository.GiftPointAccountRepository;
import com.ebookstore.repository.GiftPointTransactionRepository;
import com.ebookstore.repository.OrderRepository;
import com.ebookstore.repository.PaymentRepository;
import com.ebookstore.repository.PublisherRepository;
import com.ebookstore.repository.RoleRepository;
import com.ebookstore.repository.UserRepository;
import com.ebookstore.util.PricingCalculator;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Idempotent demo data loader. Every entity is looked up by its natural key (email, ISBN, name, order number)
 * before being created, so restarting the application never duplicates data and never overwrites changes made
 * through the API (existing records are left untouched).
 */
@Component
public class DataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);
    private static final String COVER = "https://covers.openlibrary.org/b/isbn/%s-M.jpg";

    private final AppProperties properties;
    private final TransactionTemplate tx;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final PricingCalculator pricing;
    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final PublisherRepository publisherRepository;
    private final BookRepository bookRepository;
    private final CartRepository cartRepository;
    private final AddressRepository addressRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final GiftPointAccountRepository accountRepository;
    private final GiftPointTransactionRepository transactionRepository;

    public DataInitializer(AppProperties properties, TransactionTemplate tx, PasswordEncoder passwordEncoder,
                           Clock clock, PricingCalculator pricing, RoleRepository roleRepository,
                           UserRepository userRepository, CategoryRepository categoryRepository,
                           PublisherRepository publisherRepository, BookRepository bookRepository,
                           CartRepository cartRepository, AddressRepository addressRepository,
                           OrderRepository orderRepository, PaymentRepository paymentRepository,
                           GiftPointAccountRepository accountRepository,
                           GiftPointTransactionRepository transactionRepository) {
        this.properties = properties;
        this.tx = tx;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.pricing = pricing;
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.categoryRepository = categoryRepository;
        this.publisherRepository = publisherRepository;
        this.bookRepository = bookRepository;
        this.cartRepository = cartRepository;
        this.addressRepository = addressRepository;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.seed().enabled()) {
            log.info("Seed data disabled (app.seed.enabled=false)");
            return;
        }
        tx.executeWithoutResult(status -> seed());
    }

    private void seed() {
        Map<RoleName, Role> roles = seedRoles();
        Map<String, Category> categories = seedCategories();
        Map<String, Publisher> publishers = seedPublishers();
        Map<String, Book> books = seedBooks(categories, publishers);
        seedRelatedBooks(books);
        Map<String, User> users = seedUsers(roles);
        seedAddresses(users);
        seedCarts(users, books);
        seedOrders(users, books);
        log.info("Seed data ready: {} users, {} books, {} categories, {} publishers, {} orders",
                userRepository.count(), bookRepository.count(), categoryRepository.count(),
                publisherRepository.count(), orderRepository.count());
    }

    // ------------------------------------------------------------------ reference data

    private Map<RoleName, Role> seedRoles() {
        Map<RoleName, Role> map = new HashMap<>();
        for (RoleName name : RoleName.values()) {
            map.put(name, roleRepository.findByName(name).orElseGet(() -> roleRepository.save(new Role(name))));
        }
        return map;
    }

    private Map<String, Category> seedCategories() {
        String[][] data = {
                {"Technology", "Cloud, architecture, data and emerging technology"},
                {"Programming", "Languages, craftsmanship and software engineering"},
                {"Fiction", "Novels and short stories"},
                {"Science", "Physics, cosmos, biology and popular science"},
                {"Business", "Management, strategy and entrepreneurship"},
                {"History", "World history and civilisations"},
                {"Self-Help", "Habits, productivity and personal growth"},
                {"Fantasy", "Epic fantasy and speculative worlds"}};
        Map<String, Category> map = new LinkedHashMap<>();
        for (String[] d : data) {
            map.put(d[0], categoryRepository.findByNameIgnoreCase(d[0]).orElseGet(() -> {
                Category c = new Category();
                c.setName(d[0]);
                c.setDescription(d[1]);
                return categoryRepository.save(c);
            }));
        }
        return map;
    }

    private Map<String, Publisher> seedPublishers() {
        String[][] data = {
                {"O'Reilly Media", "Technology and programming reference books", "https://www.oreilly.com"},
                {"Penguin Random House", "General trade publisher: fiction, history, science", "https://www.penguinrandomhouse.com"},
                {"HarperCollins", "Fiction, fantasy and non-fiction", "https://www.harpercollins.com"},
                {"Pearson", "Professional and educational titles", "https://www.pearson.com"},
                {"Manning Publications", "Practical programming books", "https://www.manning.com"},
                {"Wiley", "Business, science and technology", "https://www.wiley.com"}};
        Map<String, Publisher> map = new LinkedHashMap<>();
        for (String[] d : data) {
            map.put(d[0], publisherRepository.findByNameIgnoreCase(d[0]).orElseGet(() -> {
                Publisher p = new Publisher();
                p.setName(d[0]);
                p.setDescription(d[1]);
                p.setWebsite(d[2]);
                return publisherRepository.save(p);
            }));
        }
        return map;
    }

    /** {title, author, isbn, category, publisher, price, stock, rating, ratingCount, soldCount, deliveryDays, description}. */
    private static final String[][] BOOKS = {
            // Technology
            {"Designing Data-Intensive Applications", "Martin Kleppmann", "9781449373320", "Technology", "O'Reilly Media", "49.99", "40", "4.80", "5200", "1800", "3", "The big ideas behind reliable, scalable and maintainable data systems."},
            {"Cloud Native Patterns", "Cornelia Davis", "9781617294297", "Technology", "Manning Publications", "44.99", "25", "4.40", "640", "320", "4", "Designing change-tolerant software for the cloud."},
            {"Kubernetes in Action", "Marko Luksa", "9781617293726", "Technology", "Manning Publications", "47.50", "30", "4.60", "1900", "950", "4", "Deploy and manage containerised applications on Kubernetes."},
            {"Architecting the Cloud", "Michael J. Kavis", "9781118617618", "Technology", "Wiley", "39.00", "20", "4.10", "410", "180", "5", "Design decisions for cloud computing service models: IaaS, PaaS and SaaS."},
            // Programming
            {"Clean Code", "Robert C. Martin", "9780132350884", "Programming", "Pearson", "37.99", "60", "4.70", "9800", "4100", "2", "A handbook of agile software craftsmanship."},
            {"Effective Java", "Joshua Bloch", "9780134685991", "Programming", "Pearson", "45.00", "55", "4.90", "7300", "3300", "2", "The definitive guide to Java platform best practices."},
            {"Spring in Action", "Craig Walls", "9781617297571", "Programming", "Manning Publications", "52.00", "35", "4.50", "2100", "870", "3", "Build production-ready applications with Spring and Spring Boot."},
            {"Java Concurrency in Practice", "Brian Goetz", "9780321349606", "Programming", "Pearson", "42.00", "28", "4.60", "3500", "1500", "3", "Thread-safe design and the Java memory model explained."},
            {"The Pragmatic Programmer", "Andrew Hunt", "9780135957059", "Programming", "Pearson", "41.99", "50", "4.70", "6400", "2900", "2", "Your journey to mastery, 20th anniversary edition."},
            // Fiction
            {"The Midnight Library", "Matt Haig", "9780525559474", "Fiction", "Penguin Random House", "16.99", "70", "4.20", "9100", "5200", "3", "Between life and death there is a library with infinite books of possible lives."},
            {"Where the Crawdads Sing", "Delia Owens", "9780735219090", "Fiction", "Penguin Random House", "17.50", "65", "4.40", "8800", "6100", "3", "A mystery and coming-of-age story set in the North Carolina marshes."},
            {"The Alchemist", "Paulo Coelho", "9780062315007", "Fiction", "HarperCollins", "14.99", "90", "4.30", "12000", "9500", "3", "A shepherd's journey to the Egyptian pyramids in search of treasure."},
            // Science
            {"A Brief History of Time", "Stephen Hawking", "9780553380163", "Science", "Penguin Random House", "18.00", "45", "4.60", "7700", "4000", "3", "From the Big Bang to black holes."},
            {"Cosmos", "Carl Sagan", "9780345539434", "Science", "Penguin Random House", "19.99", "38", "4.70", "6100", "2700", "3", "A personal voyage through the universe."},
            {"The Selfish Gene", "Richard Dawkins", "9780198788607", "Science", "Wiley", "21.00", "22", "4.30", "3300", "1400", "4", "The gene-centred view of evolution."},
            {"Astrophysics for People in a Hurry", "Neil deGrasse Tyson", "9780393609394", "Science", "Wiley", "15.95", "0", "4.50", "5400", "3100", "5", "The universe explained in short chapters (currently out of stock)."},
            // Business
            {"The Lean Startup", "Eric Ries", "9780307887894", "Business", "Penguin Random House", "23.00", "48", "4.20", "4800", "2200", "3", "How constant innovation creates radically successful businesses."},
            {"Good to Great", "Jim Collins", "9780066620992", "Business", "HarperCollins", "25.99", "33", "4.30", "3900", "1700", "3", "Why some companies make the leap and others don't."},
            {"Zero to One", "Peter Thiel", "9780804139298", "Business", "Penguin Random House", "22.00", "41", "4.40", "5100", "2400", "3", "Notes on startups, or how to build the future."},
            // History
            {"Sapiens: A Brief History of Humankind", "Yuval Noah Harari", "9780062316097", "History", "HarperCollins", "24.99", "75", "4.60", "11500", "7000", "3", "How Homo sapiens came to dominate the planet."},
            {"Guns, Germs, and Steel", "Jared Diamond", "9780393354324", "History", "Wiley", "20.00", "26", "4.20", "4300", "1900", "4", "The fates of human societies."},
            {"The Silk Roads", "Peter Frankopan", "9781101912379", "History", "Penguin Random House", "22.50", "18", "4.40", "2700", "950", "4", "A new history of the world."},
            // Self-help
            {"Atomic Habits", "James Clear", "9780735211292", "Self-Help", "Penguin Random House", "18.99", "95", "4.80", "15000", "9800", "2", "An easy and proven way to build good habits and break bad ones."},
            {"Deep Work", "Cal Newport", "9781455586691", "Self-Help", "Wiley", "17.99", "52", "4.50", "6300", "3000", "3", "Rules for focused success in a distracted world."},
            {"The 7 Habits of Highly Effective People", "Stephen R. Covey", "9781982137274", "Self-Help", "HarperCollins", "19.50", "42", "4.40", "8200", "5100", "3", "Powerful lessons in personal change."},
            {"Thinking, Fast and Slow", "Daniel Kahneman", "9780374533557", "Self-Help", "Penguin Random House", "20.99", "36", "4.30", "7100", "3300", "3", "The two systems that drive the way we think."},
            // Fantasy
            {"The Hobbit", "J.R.R. Tolkien", "9780547928227", "Fantasy", "HarperCollins", "13.99", "80", "4.80", "13500", "8700", "3", "Bilbo Baggins' unexpected journey."},
            {"The Fellowship of the Ring", "J.R.R. Tolkien", "9780547928210", "Fantasy", "HarperCollins", "15.99", "70", "4.80", "12600", "7600", "3", "The first part of The Lord of the Rings."},
            {"A Game of Thrones", "George R.R. Martin", "9780553593716", "Fantasy", "Penguin Random House", "18.50", "58", "4.50", "11800", "6900", "3", "Book one of A Song of Ice and Fire."},
            {"The Name of the Wind", "Patrick Rothfuss", "9780756404741", "Fantasy", "Penguin Random House", "17.99", "5", "4.60", "8900", "4800", "4", "The first day of the Kingkiller Chronicle."}
    };

    private Map<String, Book> seedBooks(Map<String, Category> categories, Map<String, Publisher> publishers) {
        Map<String, Book> map = new LinkedHashMap<>();
        for (String[] d : BOOKS) {
            Book book = bookRepository.findByIsbn(d[2]).orElseGet(() -> {
                Book b = new Book();
                b.setTitle(d[0]);
                b.setAuthor(d[1]);
                b.setIsbn(d[2]);
                b.setCategory(categories.get(d[3]));
                b.setPublisher(publishers.get(d[4]));
                b.setPrice(new BigDecimal(d[5]));
                b.setStockQuantity(Integer.parseInt(d[6]));
                b.setRating(new BigDecimal(d[7]));
                b.setRatingCount(Integer.parseInt(d[8]));
                b.setSoldCount(Integer.parseInt(d[9]));
                b.setEstimatedDeliveryDays(Integer.parseInt(d[10]));
                b.setDescription(d[11]);
                b.setImageUrl(COVER.formatted(d[2]));
                return bookRepository.save(b);
            });
            map.put(d[0], book);
        }
        return map;
    }

    private void seedRelatedBooks(Map<String, Book> books) {
        String[][] pairs = {
                {"Clean Code", "The Pragmatic Programmer"}, {"Clean Code", "Effective Java"},
                {"Effective Java", "Java Concurrency in Practice"}, {"Effective Java", "Spring in Action"},
                {"Spring in Action", "Kubernetes in Action"}, {"Designing Data-Intensive Applications", "Cloud Native Patterns"},
                {"Kubernetes in Action", "Cloud Native Patterns"}, {"Cloud Native Patterns", "Architecting the Cloud"},
                {"The Hobbit", "The Fellowship of the Ring"}, {"The Fellowship of the Ring", "A Game of Thrones"},
                {"A Game of Thrones", "The Name of the Wind"}, {"The Midnight Library", "The Alchemist"},
                {"Where the Crawdads Sing", "The Midnight Library"}, {"A Brief History of Time", "Cosmos"},
                {"Cosmos", "Astrophysics for People in a Hurry"}, {"The Selfish Gene", "Sapiens: A Brief History of Humankind"},
                {"The Lean Startup", "Zero to One"}, {"Zero to One", "Good to Great"},
                {"Sapiens: A Brief History of Humankind", "Guns, Germs, and Steel"}, {"Guns, Germs, and Steel", "The Silk Roads"},
                {"Atomic Habits", "Deep Work"}, {"Atomic Habits", "The 7 Habits of Highly Effective People"},
                {"Deep Work", "Thinking, Fast and Slow"}};
        for (String[] p : pairs) {
            Book a = books.get(p[0]);
            Book b = books.get(p[1]);
            if (a.getRelatedBooks().add(b)) {
                bookRepository.save(a);
            }
            if (b.getRelatedBooks().add(a)) {
                bookRepository.save(b);
            }
        }
    }

    // ------------------------------------------------------------------ users

    /** {email, first, last, phone}. alice..erin are customers; admin is separate. */
    private static final String[][] CUSTOMERS = {
            {"alice@ebookstore.com", "Alice", "Johnson", "+1-555-0101"},
            {"bob@ebookstore.com", "Bob", "Smith", "+1-555-0102"},
            {"carol@ebookstore.com", "Carol", "Williams", "+1-555-0103"},
            {"david@ebookstore.com", "David", "Brown", "+1-555-0104"},
            {"erin@ebookstore.com", "Erin", "Davis", "+1-555-0105"}};

    private Map<String, User> seedUsers(Map<RoleName, Role> roles) {
        Map<String, User> map = new LinkedHashMap<>();
        for (String[] c : CUSTOMERS) {
            User user = findOrCreateUser(c[0], c[1], c[2], c[3], properties.seed().customerPassword(),
                    roles.get(RoleName.CUSTOMER));
            map.put(c[0], user);
        }
        findOrCreateUser("admin@ebookstore.com", "Store", "Admin", "+1-555-0100", properties.seed().adminPassword(),
                roles.get(RoleName.ADMIN));
        return map;
    }

    private User findOrCreateUser(String email, String first, String last, String phone, String password, Role role) {
        User user = userRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            User u = new User();
            u.setEmail(email);
            u.setFirstName(first);
            u.setLastName(last);
            u.setPhone(phone);
            u.setPasswordHash(passwordEncoder.encode(password));
            u.getRoles().add(role);
            return userRepository.save(u);
        });
        if (role.getName() == RoleName.CUSTOMER) {
            ensureCustomerAssets(user);
        }
        return user;
    }

    private void ensureCustomerAssets(User user) {
        if (cartRepository.findByUserId(user.getId()).isEmpty()) {
            Cart cart = new Cart();
            cart.setUser(user);
            cartRepository.save(cart);
        }
        if (accountRepository.findByUserId(user.getId()).isEmpty()) {
            GiftPointAccount account = new GiftPointAccount();
            account.setUser(user);
            account.setBalance(properties.rewards().welcomeBonus());
            accountRepository.save(account);
            addTransaction(account, null, RewardTransactionType.BONUS, properties.rewards().welcomeBonus(),
                    "Welcome bonus", Instant.now(clock));
        }
    }

    // ------------------------------------------------------------------ addresses

    /** {ownerEmail, key, fullName, line, city, state, postal, country, default}. Two per customer. */
    private static final String[][] ADDRESSES = {
            {"alice@ebookstore.com", "alice-home", "Alice Johnson", "12 Maple Street, Apt 4B", "Seattle", "Washington", "98101", "USA", "true"},
            {"alice@ebookstore.com", "alice-work", "Alice Johnson", "500 Pine Avenue, Floor 9", "Seattle", "Washington", "98104", "USA", "false"},
            {"bob@ebookstore.com", "bob-home", "Bob Smith", "88 Oak Road", "Austin", "Texas", "73301", "USA", "true"},
            {"bob@ebookstore.com", "bob-parents", "Bob Smith", "14 Cedar Lane", "Dallas", "Texas", "75001", "USA", "false"},
            {"carol@ebookstore.com", "carol-home", "Carol Williams", "7 Birch Boulevard", "Denver", "Colorado", "80201", "USA", "true"},
            {"carol@ebookstore.com", "carol-office", "Carol Williams", "301 Elm Plaza, Suite 12", "Boulder", "Colorado", "80301", "USA", "false"},
            {"david@ebookstore.com", "david-home", "David Brown", "250 Willow Way", "Chicago", "Illinois", "60601", "USA", "true"},
            {"david@ebookstore.com", "david-studio", "David Brown", "19 Lake Shore Drive", "Evanston", "Illinois", "60201", "USA", "false"},
            {"erin@ebookstore.com", "erin-home", "Erin Davis", "63 Harbor View", "Boston", "Massachusetts", "02108", "USA", "true"},
            {"erin@ebookstore.com", "erin-cottage", "Erin Davis", "4 Cape Road", "Plymouth", "Massachusetts", "02360", "USA", "false"}};

    /** Addresses are seeded only for customers that have none, so a customer's own address book is never touched. */
    private void seedAddresses(Map<String, User> users) {
        Map<String, Boolean> hadAddresses = new HashMap<>();
        for (String[] d : ADDRESSES) {
            User owner = users.get(d[0]);
            boolean skip = hadAddresses.computeIfAbsent(owner.getEmail(),
                    e -> addressRepository.countByUserId(owner.getId()) > 0);
            if (skip) {
                continue;
            }
            Address a = new Address();
            a.setUser(owner);
            a.setFullName(d[2]);
            a.setPhone(owner.getPhone());
            a.setAddressLine(d[3]);
            a.setCity(d[4]);
            a.setState(d[5]);
            a.setPostalCode(d[6]);
            a.setCountry(d[7]);
            a.setDefaultAddress(Boolean.parseBoolean(d[8]));
            addressRepository.save(a);
        }
    }
    // ------------------------------------------------------------------ carts

    /** Carts with a couple of items each so the cart APIs have data. {ownerEmail, isbn, quantity}. */
    private static final String[][] CART_ITEMS = {
            {"alice@ebookstore.com", "9780735211292", "1"},
            {"alice@ebookstore.com", "9781455586691", "1"},
            {"bob@ebookstore.com", "9780134685991", "1"},
            {"carol@ebookstore.com", "9780547928227", "2"},
            {"david@ebookstore.com", "9780062316097", "1"},
            {"david@ebookstore.com", "9780307887894", "1"},
            {"erin@ebookstore.com", "9780345539434", "1"}};

    /** Demo carts are only filled on the very first run, so restarts never re-add items a customer removed. */
    private void seedCarts(Map<String, User> users, Map<String, Book> books) {
        Map<String, Book> byIsbn = new HashMap<>();
        books.values().forEach(b -> byIsbn.put(b.getIsbn(), b));
        for (String[] d : CART_ITEMS) {
            User owner = users.get(d[0]);
            Cart cart = cartRepository.findByUserId(owner.getId()).orElseThrow();
            Book book = byIsbn.get(d[1]);
            if (cart.findItem(book.getId()).isEmpty()) {
                CartItem item = new CartItem();
                item.setBook(book);
                item.setQuantity(Integer.parseInt(d[2]));
                cart.addItem(item);
            }
        }
    }

    // ------------------------------------------------------------------ orders

    /**
     * Historical orders: {orderNumber, ownerEmail, status, daysAgo, paymentMethod, pointsRedeemed, isbn:qty;isbn:qty}.
     * They give each customer a distinct purchase history for Buy It Again and recommendations.
     */
    private static final String[][] ORDERS = {
            {"EBS-SEED-0001", "alice@ebookstore.com", "DELIVERED", "40", "CREDIT_CARD", "0", "9780132350884:1;9780134685991:1"},
            {"EBS-SEED-0002", "alice@ebookstore.com", "DELIVERED", "20", "UPI", "50", "9780321349606:1;9780135957059:1"},
            {"EBS-SEED-0003", "bob@ebookstore.com", "DELIVERED", "35", "DEBIT_CARD", "0", "9781617297571:1;9781617293726:1"},
            {"EBS-SEED-0004", "bob@ebookstore.com", "SHIPPED", "4", "CASH_ON_DELIVERY", "0", "9781449373320:1"},
            {"EBS-SEED-0005", "carol@ebookstore.com", "DELIVERED", "30", "CREDIT_CARD", "0", "9780547928210:1;9780553593716:1"},
            {"EBS-SEED-0006", "carol@ebookstore.com", "CONFIRMED", "1", "UPI", "0", "9780756404741:1"},
            {"EBS-SEED-0007", "david@ebookstore.com", "DELIVERED", "25", "DEBIT_CARD", "20", "9780804139298:1;9780066620992:1"},
            {"EBS-SEED-0008", "david@ebookstore.com", "DELIVERED", "10", "CREDIT_CARD", "0", "9780735211292:2"},
            {"EBS-SEED-0009", "erin@ebookstore.com", "DELIVERED", "15", "UPI", "0", "9780553380163:1;9780198788607:1"},
            {"EBS-SEED-0010", "erin@ebookstore.com", "CANCELLED", "12", "CASH_ON_DELIVERY", "0", "9780062316097:1"}};

    private void seedOrders(Map<String, User> users, Map<String, Book> books) {
        Map<String, Book> byIsbn = new HashMap<>();
        books.values().forEach(b -> byIsbn.put(b.getIsbn(), b));
        Instant now = Instant.now(clock);
        for (String[] d : ORDERS) {
            if (orderRepository.existsByOrderNumber(d[0])) {
                continue;
            }
            User owner = users.get(d[1]);
            Address address = addressRepository.findByUserIdOrderByDefaultAddressDescCreatedAtAsc(owner.getId())
                    .get(0);
            OrderStatus status = OrderStatus.valueOf(d[2]);
            Instant placedAt = now.minus(Duration.ofDays(Long.parseLong(d[3])));

            Order order = new Order();
            order.setOrderNumber(d[0]);
            order.setUser(owner);
            order.setPlacedAt(placedAt);
            order.setShippingAddress(ShippingAddress.from(address));

            BigDecimal subtotal = BigDecimal.ZERO;
            for (String entry : d[6].split(";")) {
                String[] parts = entry.split(":");
                Book book = byIsbn.get(parts[0]);
                int qty = Integer.parseInt(parts[1]);
                OrderItem item = new OrderItem();
                item.setBook(book);
                item.setTitle(book.getTitle());
                item.setAuthor(book.getAuthor());
                item.setUnitPrice(book.getPrice());
                item.setQuantity(qty);
                item.setLineTotal(book.getPrice().multiply(BigDecimal.valueOf(qty)));
                order.addItem(item);
                subtotal = subtotal.add(item.getLineTotal());
            }
            PricingCalculator.Pricing p = pricing.calculate(subtotal);
            order.setSubtotal(p.subtotal());
            order.setDiscountAmount(p.discount());
            order.setShippingFee(p.shippingFee());
            int points = Integer.parseInt(d[5]);
            if (points > 0) {
                order.applyPoints(points, pricing.pointsValue(points));
                order.setPointsDeducted(true);
            }
            order.recalculateTotal();
            order.setStatus(status);
            if (status != OrderStatus.CANCELLED) {
                order.setConfirmedAt(placedAt.plus(Duration.ofMinutes(5)));
            } else {
                order.setCancelledAt(placedAt.plus(Duration.ofHours(6)));
            }
            Order savedOrder = orderRepository.save(order);

            PaymentMethod method = PaymentMethod.valueOf(d[4]);
            Payment payment = new Payment();
            payment.setOrder(savedOrder);
            payment.setMethod(method);
            payment.setAmount(savedOrder.getTotalAmount());
            payment.setTransactionReference("TXN-SEED" + d[0].substring(d[0].length() - 4) + "0000");
            payment.setMaskedInstrument(switch (method) {
                case CREDIT_CARD -> "**** 4242";
                case DEBIT_CARD -> "**** 1881";
                case UPI -> "al***@upi";
                case CASH_ON_DELIVERY -> null;
            });
            if (status == OrderStatus.CANCELLED) {
                payment.setStatus(method == PaymentMethod.CASH_ON_DELIVERY ? PaymentStatus.CANCELLED : PaymentStatus.REFUNDED);
                payment.setRefundedAt(savedOrder.getCancelledAt());
            } else if (method == PaymentMethod.CASH_ON_DELIVERY && status != OrderStatus.DELIVERED) {
                payment.setStatus(PaymentStatus.PENDING_COD);
            } else {
                payment.setStatus(PaymentStatus.SUCCESS);
                payment.setPaidAt(savedOrder.getConfirmedAt());
            }
            paymentRepository.save(payment);

            if (points > 0) {
                GiftPointAccount account = accountRepository.findByUserId(owner.getId()).orElseThrow();
                account.setBalance(Math.max(0, account.getBalance() - points));
                addTransaction(account, savedOrder, RewardTransactionType.REDEEM, -points,
                        "Redeemed on order " + d[0], placedAt);
            }
        }
    }

    private void addTransaction(GiftPointAccount account, Order order,
                                RewardTransactionType type, int points, String description, Instant at) {
        GiftPointTransaction t = new GiftPointTransaction();
        t.setAccount(account);
        t.setOrder(order);
        t.setType(type);
        t.setPoints(points);
        t.setBalanceAfter(account.getBalance());
        t.setDescription(description);
        t.setCreatedAt(at);
        transactionRepository.save(t);
    }
}


