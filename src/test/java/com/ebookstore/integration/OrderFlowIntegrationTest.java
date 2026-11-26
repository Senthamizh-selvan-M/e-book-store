package com.ebookstore.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** End-to-end customer journeys: addresses, checkout, payment, rewards, cancellation, buy again, recommendations. */
class OrderFlowIntegrationTest extends AbstractIntegrationTest {

    private int stock(com.ebookstore.entity.Book b) {
        return jdbc.queryForObject("select stock_quantity from books where id = ?", Integer.class, b.getId());
    }

    private int balance(String email) {
        return jdbc.queryForObject("select a.balance from gift_point_accounts a join users u on u.id = a.user_id "
                + "where u.email = ?", Integer.class, email);
    }

    private void backdate(String orderId, int hours) {
        jdbc.update("update orders set placed_at = placed_at - make_interval(hours => ?) where id = ?::uuid",
                hours, orderId);
    }

    // ---- addresses ------------------------------------------------------------------------------------------

    @Test
    void addressCrudAndDefaultHandling() throws Exception {
        String token = customerToken("a@test.com");
        String first = createAddress(token);
        Map<String, Object> second = Map.of("fullName", "Bob", "phone", "1", "addressLine", "2 Elm", "city", "Dallas",
                "state", "TX", "postalCode", "75001", "country", "USA", "defaultAddress", true);
        String secondId = json(send(post("/api/v1/addresses"), token, second).andExpect(status().isCreated()))
                .get("id").asText();

        getAs(token, "/api/v1/addresses").andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(secondId))
                .andExpect(jsonPath("$[0].defaultAddress").value(true))
                .andExpect(jsonPath("$[1].defaultAddress").value(false));

        send(put("/api/v1/addresses/" + first), token, Map.of("fullName", "Alice 2", "phone", "1", "addressLine", "x",
                "city", "c", "state", "s", "postalCode", "p", "country", "USA", "defaultAddress", false))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("Alice 2"));

        send(delete("/api/v1/addresses/" + secondId), token, null).andExpect(status().isNoContent());
        getAs(token, "/api/v1/addresses").andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].defaultAddress").value(true));
    }

    @Test
    void addressValidation() throws Exception {
        String token = customerToken("a@test.com");
        send(post("/api/v1/addresses"), token, Map.of("fullName", "", "phone", "1")).andExpect(status().isBadRequest());
    }

    @Test
    void customerCannotTouchAnotherCustomersAddress() throws Exception {
        String alice = customerToken("alice@test.com");
        String bob = customerToken("bob@test.com");
        String aliceAddress = createAddress(alice);
        Map<String, Object> body = Map.of("fullName", "X", "phone", "1", "addressLine", "x", "city", "c",
                "state", "s", "postalCode", "p", "country", "c", "defaultAddress", false);
        send(put("/api/v1/addresses/" + aliceAddress), bob, body).andExpect(status().isNotFound());
        send(delete("/api/v1/addresses/" + aliceAddress), bob, null).andExpect(status().isNotFound());
        getAs(bob, "/api/v1/addresses").andExpect(jsonPath("$", hasSize(0)));
    }

    // ---- checkout & payment ---------------------------------------------------------------------------------

    @Test
    void successfulCardPurchaseConfirmsOrderAndUpdatesStockCartAndPayment() throws Exception {
        String token = customerToken("a@test.com");
        addToCart(token, cleanCode, 2);
        String addressId = createAddress(token);
        String orderId = checkout(token, addressId, null);

        assertThat(stock(cleanCode)).isEqualTo(8); // reserved at checkout
        getAs(token, "/api/v1/orders/" + orderId).andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.totalAmount").value(60.00));

        pay(token, orderId, creditCard("4242")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.maskedInstrument").value("**** 4242"))
                .andExpect(jsonPath("$.transactionReference").value(org.hamcrest.Matchers.startsWith("TXN-")));

        getAs(token, "/api/v1/orders/" + orderId).andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.cancellable").value(true))
                .andExpect(jsonPath("$.payment.status").value("SUCCESS"))
                .andExpect(jsonPath("$.shippingAddress.city").value("Austin"))
                .andExpect(jsonPath("$.items", hasSize(1)));
        getAs(token, "/api/v1/cart").andExpect(jsonPath("$.items", hasSize(0)));
        assertThat(stock(cleanCode)).isEqualTo(8);
        assertThat(jdbc.queryForObject("select sold_count from books where id = ?", Integer.class,
                cleanCode.getId())).isEqualTo(2);
    }

    @Test
    void paymentDetailsAreRetrievableAndNoCardDataIsStored() throws Exception {
        String token = customerToken("a@test.com");
        String orderId = placeConfirmedOrder(token, cleanCode, 1, null);
        String paymentId = jdbc.queryForObject("select id::text from payments", String.class);

        getAs(token, "/api/v1/payments/" + paymentId).andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(orderId))
                .andExpect(jsonPath("$.method").value("CREDIT_CARD"));
        String masked = jdbc.queryForObject("select masked_instrument from payments", String.class);
        assertThat(masked).isEqualTo("**** 4242").doesNotContain("4242424242424242");
        assertThat(jdbc.queryForList("select column_name from information_schema.columns where table_name='payments'",
                String.class)).noneMatch(c -> c.contains("cvv") || c.contains("card_number"));
    }

    @Test
    void failedPaymentDoesNotConfirmOrderAndReleasesStock() throws Exception {
        String token = customerToken("a@test.com");
        addToCart(token, cleanCode, 2);
        String orderId = checkout(token, createAddress(token), null);

        pay(token, orderId, creditCard("0000")).andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("declined")));

        getAs(token, "/api/v1/orders/" + orderId).andExpect(jsonPath("$.status").value("PAYMENT_FAILED"))
                .andExpect(jsonPath("$.payment.status").value("FAILED"));
        assertThat(stock(cleanCode)).isEqualTo(10);
        getAs(token, "/api/v1/cart").andExpect(jsonPath("$.items", hasSize(1))); // cart kept for retry
        assertThat(jdbc.queryForObject("select count(*) from payments where status='FAILED'", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void failedUpiPaymentAndSimulatedOutcome() throws Exception {
        String token = customerToken("a@test.com");
        addToCart(token, cleanCode, 1);
        String orderId = checkout(token, createAddress(token), null);
        pay(token, orderId, Map.of("method", "UPI", "upiId", "bob@fail")).andExpect(status().isPaymentRequired());

        String second = checkout(token, createAddress(token), null);
        pay(token, second, Map.of("method", "DEBIT_CARD", "cardLastFour", "1111", "simulateOutcome", "FAILURE"))
                .andExpect(status().isPaymentRequired());
    }

    @Test
    void upiPaymentSucceedsAndIsMasked() throws Exception {
        String token = customerToken("a@test.com");
        addToCart(token, cleanCode, 1);
        String orderId = checkout(token, createAddress(token), null);
        pay(token, orderId, Map.of("method", "UPI", "upiId", "alice@okbank")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.maskedInstrument").value("al***@okbank"));
    }

    @Test
    void cashOnDeliveryConfirmsOrderWithPendingCodPayment() throws Exception {
        String token = customerToken("a@test.com");
        addToCart(token, cleanCode, 1);
        String orderId = checkout(token, createAddress(token), null);

        pay(token, orderId, Map.of("method", "CASH_ON_DELIVERY")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_COD"));
        getAs(token, "/api/v1/orders/" + orderId).andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void duplicatePaymentIsPrevented() throws Exception {
        String token = customerToken("a@test.com");
        String orderId = placeConfirmedOrder(token, cleanCode, 1, null);
        pay(token, orderId, creditCard("4242")).andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("select count(*) from payments", Integer.class)).isEqualTo(1);
    }

    @Test
    void paymentValidation() throws Exception {
        String token = customerToken("a@test.com");
        addToCart(token, cleanCode, 1);
        String orderId = checkout(token, createAddress(token), null);
        pay(token, orderId, Map.of("method", "CREDIT_CARD")).andExpect(status().isBadRequest());
        pay(token, orderId, Map.of("method", "UPI")).andExpect(status().isBadRequest());
        pay(token, orderId, Map.of("method", "CREDIT_CARD", "cardLastFour", "42")).andExpect(status().isBadRequest());
        pay(token, orderId, Map.of("method", "BITCOIN")).andExpect(status().isBadRequest());
        pay(token, UUID.randomUUID().toString(), Map.of("method", "CASH_ON_DELIVERY")).andExpect(status().isNotFound());
    }

    // ---- checkout validations -------------------------------------------------------------------------------

    @Test
    void checkoutWithEmptyCartInvalidAddressOrInsufficientStockFails() throws Exception {
        String token = customerToken("a@test.com");
        String addressId = createAddress(token);
        send(post("/api/v1/orders/checkout"), token, Map.of("addressId", addressId)).andExpect(status().isBadRequest());

        addToCart(token, dune, 3);
        send(post("/api/v1/orders/checkout"), token, Map.of("addressId", UUID.randomUUID().toString()))
                .andExpect(status().isNotFound());

        // someone else buys the stock in the meantime
        jdbc.update("update books set stock_quantity = 1 where id = ?", dune.getId());
        send(post("/api/v1/orders/checkout"), token, Map.of("addressId", addressId))
                .andExpect(status().isConflict());
        assertThat(stock(dune)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from orders", Integer.class)).isZero();
    }

    @Test
    void customerCannotCheckoutWithAnotherCustomersAddress() throws Exception {
        String alice = customerToken("alice@test.com");
        String bob = customerToken("bob@test.com");
        String aliceAddress = createAddress(alice);
        addToCart(bob, cleanCode, 1);
        send(post("/api/v1/orders/checkout"), bob, Map.of("addressId", aliceAddress)).andExpect(status().isNotFound());
    }

    @Test
    void secondCheckoutSupersedesUnpaidOrderAndReleasesItsStock() throws Exception {
        String token = customerToken("a@test.com");
        addToCart(token, cleanCode, 2);
        String addressId = createAddress(token);
        String first = checkout(token, addressId, null);
        assertThat(stock(cleanCode)).isEqualTo(8);
        String second = checkout(token, addressId, null);
        assertThat(stock(cleanCode)).isEqualTo(8);
        getAs(token, "/api/v1/orders/" + first).andExpect(jsonPath("$.status").value("CANCELLED"));
        getAs(token, "/api/v1/orders/" + second).andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));
    }

    @Test
    void checkoutNeverOversellsUnderConcurrency() throws Exception {
        String[] tokens = new String[5];
        String[] addresses = new String[5];
        for (int i = 0; i < 5; i++) {
            tokens[i] = customerToken("c" + i + "@test.com");
            addresses[i] = createAddress(tokens[i]);
            addToCart(tokens[i], dune, 1);
        }
        jdbc.update("update books set stock_quantity = 2 where id = ?", dune.getId());

        var pool = java.util.concurrent.Executors.newFixedThreadPool(5);
        var results = new java.util.concurrent.CopyOnWriteArrayList<Integer>();
        var latch = new java.util.concurrent.CountDownLatch(1);
        for (int i = 0; i < 5; i++) {
            final int n = i;
            pool.submit(() -> {
                try {
                    latch.await();
                    results.add(send(post("/api/v1/orders/checkout"), tokens[n], Map.of("addressId", addresses[n]))
                            .andReturn().getResponse().getStatus());
                } catch (Exception e) {
                    results.add(-1);
                }
            });
        }
        latch.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(30, java.util.concurrent.TimeUnit.SECONDS)).isTrue();

        assertThat(results).filteredOn(s -> s == 201).hasSize(2);
        assertThat(results).filteredOn(s -> s == 409).hasSize(3);
        assertThat(stock(dune)).isZero();
    }

    // ---- order history, buy again, recommendations ----------------------------------------------------------

    @Test
    void orderHistoryIsPagedNewestFirstAndPrivate() throws Exception {
        String alice = customerToken("alice@test.com");
        String bob = customerToken("bob@test.com");
        String first = placeConfirmedOrder(alice, cleanCode, 1, null);
        String second = placeConfirmedOrder(alice, dune, 1, null);

        getAs(alice, "/api/v1/orders?page=0&size=1").andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(second));
        getAs(alice, "/api/v1/orders").andExpect(jsonPath("$.content", hasSize(2)));
        getAs(bob, "/api/v1/orders").andExpect(jsonPath("$.content", hasSize(0)));
        getAs(bob, "/api/v1/orders/" + first).andExpect(status().isNotFound()); // another customer's order
        getAs(alice, "/api/v1/orders?size=0").andExpect(status().isBadRequest());
    }

    @Test
    void previousPurchasesAndBuyItAgain() throws Exception {
        String token = customerToken("a@test.com");
        String orderId = placeConfirmedOrder(token, dune, 2, null);
        getAs(token, "/api/v1/orders/previous-purchases").andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].book.title").value("Dune"))
                .andExpect(jsonPath("$[0].timesPurchased").value(2));

        // only 1 copy is left in stock (3 - 2), so buy-again adds what is available
        send(post("/api/v1/orders/" + orderId + "/buy-again"), token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.addedBookIds", hasSize(1)))
                .andExpect(jsonPath("$.cart.items[0].quantity").value(1));

        jdbc.update("update books set stock_quantity = 0 where id = ?", dune.getId());
        send(delete("/api/v1/cart"), token, null).andExpect(status().isOk());
        send(post("/api/v1/orders/" + orderId + "/buy-again"), token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.addedBookIds", hasSize(0)))
                .andExpect(jsonPath("$.skipped[0].reason").value("Out of stock"));
        send(post("/api/v1/orders/" + UUID.randomUUID() + "/buy-again"), token, null)
                .andExpect(status().isNotFound());
    }

    @Test
    void recommendationsFollowPurchaseHistoryAndExcludeCartAndOwnedBooks() throws Exception {
        String token = customerToken("a@test.com");
        placeConfirmedOrder(token, cleanCode, 1, null);

        getAs(token, "/api/v1/recommendations").andExpect(status().isOk())
                .andExpect(jsonPath("$[0].book.title").value("Refactoring"))
                .andExpect(jsonPath("$[0].reasons", hasSize(org.hamcrest.Matchers.greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$[*].book.title", not(hasItem("Clean Code"))))
                .andExpect(jsonPath("$[*].book.title", not(hasItem("Sold Out Novel"))));

        addToCart(token, refactoring, 1);
        getAs(token, "/api/v1/recommendations").andExpect(jsonPath("$[*].book.title", not(hasItem("Refactoring"))));
        getAs(token, "/api/v1/recommendations?limit=0").andExpect(status().isBadRequest());
    }

    @Test
    void customerWithoutHistoryGetsPopularBooks() throws Exception {
        String token = customerToken("new@test.com");
        getAs(token, "/api/v1/recommendations").andExpect(status().isOk())
                .andExpect(jsonPath("$[0].reasons[0]").value("Popular with other readers"));
    }

    // ---- rewards --------------------------------------------------------------------------------------------

    @Test
    void rewardBalanceAndTransactionHistory() throws Exception {
        String token = customerToken("a@test.com");
        getAs(token, "/api/v1/rewards/balance").andExpect(jsonPath("$.balance").value(100))
                .andExpect(jsonPath("$.pointValue").value(0.10)).andExpect(jsonPath("$.balanceValue").value(10.00));
        getAs(token, "/api/v1/rewards/transactions").andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].type").value("BONUS"));
    }

    @Test
    void redeemingPointsAtCheckoutReducesTotalAndDeductsOnConfirmation() throws Exception {
        String token = customerToken("a@test.com");
        addToCart(token, cleanCode, 2); // 60.00
        String orderId = checkout(token, createAddress(token), 50); // 50 pts = 5.00

        getAs(token, "/api/v1/orders/" + orderId).andExpect(jsonPath("$.pointsRedeemed").value(50))
                .andExpect(jsonPath("$.pointsDiscount").value(5.00)).andExpect(jsonPath("$.totalAmount").value(55.00));
        assertThat(balance("a@test.com")).isEqualTo(100); // not deducted until payment succeeds

        pay(token, orderId, creditCard("4242")).andExpect(status().isCreated());
        assertThat(balance("a@test.com")).isEqualTo(50);
        getAs(token, "/api/v1/rewards/transactions").andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].type").value("REDEEM"))
                .andExpect(jsonPath("$.content[0].points").value(-50))
                .andExpect(jsonPath("$.content[0].balanceAfter").value(50));
    }

    @Test
    void redeemEndpointAppliesPointsToPendingOrderOnlyOnce() throws Exception {
        String token = customerToken("a@test.com");
        addToCart(token, cleanCode, 2);
        String orderId = checkout(token, createAddress(token), null);
        Map<String, Object> redeem = Map.of("orderId", orderId, "points", 40);

        send(post("/api/v1/rewards/redeem"), token, redeem).andExpect(status().isOk())
                .andExpect(jsonPath("$.pointsRedeemed").value(40)).andExpect(jsonPath("$.totalAmount").value(56.00));
        send(post("/api/v1/rewards/redeem"), token, redeem).andExpect(status().isConflict()); // duplicate redemption
    }

    @Test
    void redeemingMoreThanBalanceOrInvalidPointsFails() throws Exception {
        String token = customerToken("a@test.com");
        addToCart(token, cleanCode, 2);
        String orderId = checkout(token, createAddress(token), null);
        send(post("/api/v1/rewards/redeem"), token, Map.of("orderId", orderId, "points", 101))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Insufficient")));
        send(post("/api/v1/rewards/redeem"), token, Map.of("orderId", orderId, "points", 0))
                .andExpect(status().isBadRequest());
        send(post("/api/v1/rewards/redeem"), token, Map.of("orderId", orderId, "points", -5))
                .andExpect(status().isBadRequest());
        assertThat(balance("a@test.com")).isEqualTo(100);
    }

    @Test
    void checkoutWithMorePointsThanBalanceFailsAndReservesNothing() throws Exception {
        String token = customerToken("a@test.com");
        addToCart(token, cleanCode, 2);
        send(post("/api/v1/orders/checkout"), token, Map.of("addressId", createAddress(token), "pointsToRedeem", 500))
                .andExpect(status().isBadRequest());
        assertThat(stock(cleanCode)).isEqualTo(10);
    }

    @Test
    void redeemOnAnotherCustomersOrderIs404() throws Exception {
        String alice = customerToken("alice@test.com");
        String bob = customerToken("bob@test.com");
        addToCart(alice, cleanCode, 2);
        String orderId = checkout(alice, createAddress(alice), null);
        send(post("/api/v1/rewards/redeem"), bob, Map.of("orderId", orderId, "points", 10))
                .andExpect(status().isNotFound());
    }

    // ---- cancellation ---------------------------------------------------------------------------------------

    @Test
    void cancellationWithin48HoursRestoresStockPointsAndRefundsPayment() throws Exception {
        String token = customerToken("a@test.com");
        String orderId = placeConfirmedOrder(token, cleanCode, 2, 50);
        assertThat(balance("a@test.com")).isEqualTo(50);
        assertThat(stock(cleanCode)).isEqualTo(8);
        backdate(orderId, 47);

        send(post("/api/v1/orders/" + orderId + "/cancel"), token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED")).andExpect(jsonPath("$.cancellable").value(false))
                .andExpect(jsonPath("$.payment.status").value("REFUNDED"));

        assertThat(stock(cleanCode)).isEqualTo(10);
        assertThat(balance("a@test.com")).isEqualTo(100);
        assertThat(jdbc.queryForObject("select sold_count from books where id = ?", Integer.class, cleanCode.getId()))
                .isZero();
        getAs(token, "/api/v1/rewards/transactions").andExpect(jsonPath("$.content[0].type").value("RESTORE"))
                .andExpect(jsonPath("$.content[0].points").value(50));
    }

    @Test
    void cancellingCashOnDeliveryOrderCancelsPayment() throws Exception {
        String token = customerToken("a@test.com");
        addToCart(token, cleanCode, 1);
        String orderId = checkout(token, createAddress(token), null);
        pay(token, orderId, Map.of("method", "CASH_ON_DELIVERY")).andExpect(status().isCreated());
        send(post("/api/v1/orders/" + orderId + "/cancel"), token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.payment.status").value("CANCELLED"));
    }

    @Test
    void cancellationAfter48HoursIsRejected() throws Exception {
        String token = customerToken("a@test.com");
        String orderId = placeConfirmedOrder(token, cleanCode, 1, null);
        backdate(orderId, 49);

        send(post("/api/v1/orders/" + orderId + "/cancel"), token, null).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("48")));
        getAs(token, "/api/v1/orders/" + orderId).andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.cancellable").value(false));
        assertThat(stock(cleanCode)).isEqualTo(9);
    }

    @Test
    void duplicateCancellationIsRejectedAndDoesNotRestoreStockTwice() throws Exception {
        String token = customerToken("a@test.com");
        String orderId = placeConfirmedOrder(token, cleanCode, 1, 20);
        send(post("/api/v1/orders/" + orderId + "/cancel"), token, null).andExpect(status().isOk());
        send(post("/api/v1/orders/" + orderId + "/cancel"), token, null).andExpect(status().isUnprocessableEntity());
        assertThat(stock(cleanCode)).isEqualTo(10);
        assertThat(balance("a@test.com")).isEqualTo(100);
    }

    @Test
    void deliveredOrderCannotBeCancelledAndAdminFulfilmentFlowWorks() throws Exception {
        String token = customerToken("a@test.com");
        String admin = adminToken();
        String orderId = placeConfirmedOrder(token, cleanCode, 1, null);

        send(patch("/api/v1/admin/orders/" + orderId + "/status"), admin, Map.of("status", "DELIVERED"))
                .andExpect(status().isBadRequest()); // must go through PROCESSING and SHIPPED
        for (String s : new String[] {"PROCESSING", "SHIPPED", "DELIVERED"}) {
            send(patch("/api/v1/admin/orders/" + orderId + "/status"), admin, Map.of("status", s))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(s));
        }
        send(post("/api/v1/orders/" + orderId + "/cancel"), token, null).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Delivered")));
    }

    @Test
    void cancellingPendingPaymentOrderReleasesReservedStock() throws Exception {
        String token = customerToken("a@test.com");
        addToCart(token, cleanCode, 3);
        String orderId = checkout(token, createAddress(token), null);
        assertThat(stock(cleanCode)).isEqualTo(7);
        send(post("/api/v1/orders/" + orderId + "/cancel"), token, null).andExpect(status().isOk());
        assertThat(stock(cleanCode)).isEqualTo(10);
    }

    @Test
    void customerCannotCancelAnotherCustomersOrder() throws Exception {
        String alice = customerToken("alice@test.com");
        String bob = customerToken("bob@test.com");
        String orderId = placeConfirmedOrder(alice, cleanCode, 1, null);
        send(post("/api/v1/orders/" + orderId + "/cancel"), bob, null).andExpect(status().isNotFound());
        getAs(alice, "/api/v1/orders/" + orderId).andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void customerCannotPayForOrReadAnotherCustomersPayment() throws Exception {
        String alice = customerToken("alice@test.com");
        String bob = customerToken("bob@test.com");
        addToCart(alice, cleanCode, 1);
        String pending = checkout(alice, createAddress(alice), null);
        pay(bob, pending, creditCard("4242")).andExpect(status().isNotFound());

        pay(alice, pending, creditCard("4242")).andExpect(status().isCreated());
        String paymentId = jdbc.queryForObject("select id::text from payments", String.class);
        getAs(bob, "/api/v1/payments/" + paymentId).andExpect(status().isNotFound());
        getAs(alice, "/api/v1/payments/" + paymentId).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/payments/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
    }
}
