package com.ebookstore.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CartApiIntegrationTest extends AbstractIntegrationTest {

    @Test
    void emptyCartIsReturnedForNewCustomer() throws Exception {
        String token = customerToken("c@test.com");
        getAs(token, "/api/v1/cart").andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)))
                .andExpect(jsonPath("$.totalQuantity").value(0))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void addItemCalculatesSubtotalQuantityAndFinalValue() throws Exception {
        String token = customerToken("c@test.com");
        send(post("/api/v1/cart/items"), token, Map.of("bookId", cleanCode.getId().toString(), "quantity", 2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.totalQuantity").value(2))
                .andExpect(jsonPath("$.subtotal").value(60.00))
                .andExpect(jsonPath("$.shippingFee").value(0))
                .andExpect(jsonPath("$.total").value(60.00));
        addToCart(token, dune, 1);
        getAs(token, "/api/v1/cart").andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.totalQuantity").value(3))
                .andExpect(jsonPath("$.subtotal").value(80.00));
        assertThat(jdbc.queryForObject("select count(*) from cart_items", Integer.class)).isEqualTo(2);
    }

    @Test
    void cartPricingAppliesShippingFeeAndDiscount() throws Exception {
        String token = customerToken("c@test.com");
        addToCart(token, dune, 1); // 20.00 < 50 -> shipping 4.99
        getAs(token, "/api/v1/cart").andExpect(jsonPath("$.shippingFee").value(4.99))
                .andExpect(jsonPath("$.total").value(24.99));
        addToCart(token, refactoring, 3); // 20 + 135 = 155 -> 5% discount
        getAs(token, "/api/v1/cart").andExpect(jsonPath("$.discountAmount").value(7.75))
                .andExpect(jsonPath("$.total").value(147.25));
    }

    @Test
    void addingSameBookTwiceMergesQuantity() throws Exception {
        String token = customerToken("c@test.com");
        addToCart(token, cleanCode, 2);
        addToCart(token, cleanCode, 3);
        getAs(token, "/api/v1/cart").andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].quantity").value(5));
    }

    @Test
    void updateQuantityAndRemoveItemAndClearCart() throws Exception {
        String token = customerToken("c@test.com");
        addToCart(token, cleanCode, 1);
        addToCart(token, dune, 1);
        send(put("/api/v1/cart/items/" + cleanCode.getId()), token, Map.of("quantity", 4))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalQuantity").value(5));
        send(delete("/api/v1/cart/items/" + dune.getId()), token, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.items", hasSize(1)));
        send(delete("/api/v1/cart"), token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)));
        assertThat(jdbc.queryForObject("select count(*) from cart_items", Integer.class)).isZero();
    }

    @Test
    void updateOrRemoveOfItemNotInCartIs404() throws Exception {
        String token = customerToken("c@test.com");
        send(put("/api/v1/cart/items/" + dune.getId()), token, Map.of("quantity", 1)).andExpect(status().isNotFound());
        send(delete("/api/v1/cart/items/" + dune.getId()), token, null).andExpect(status().isNotFound());
    }

    @Test
    void stockIsValidatedOnAddAndUpdate() throws Exception {
        String token = customerToken("c@test.com");
        send(post("/api/v1/cart/items"), token, Map.of("bookId", dune.getId().toString(), "quantity", 4))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("Only 3 copies of 'Dune' are available"));
        send(post("/api/v1/cart/items"), token, Map.of("bookId", soldOut.getId().toString(), "quantity", 1))
                .andExpect(status().isConflict());
        addToCart(token, dune, 2);
        send(put("/api/v1/cart/items/" + dune.getId()), token, Map.of("quantity", 4)).andExpect(status().isConflict());
        send(post("/api/v1/cart/items"), token, Map.of("bookId", dune.getId().toString(), "quantity", 2))
                .andExpect(status().isConflict()); // 2 + 2 > 3
    }

    @Test
    void invalidQuantitiesAndBooksAreRejected() throws Exception {
        String token = customerToken("c@test.com");
        for (int q : new int[] {0, -1, 21}) {
            send(post("/api/v1/cart/items"), token, Map.of("bookId", cleanCode.getId().toString(), "quantity", q))
                    .andExpect(status().isBadRequest());
        }
        send(post("/api/v1/cart/items"), token, Map.of("quantity", 1)).andExpect(status().isBadRequest());
        send(post("/api/v1/cart/items"), token, Map.of("bookId", UUID.randomUUID().toString(), "quantity", 1))
                .andExpect(status().isNotFound());
    }

    @Test
    void eachCustomerHasAnIsolatedCart() throws Exception {
        String alice = customerToken("alice@test.com");
        String bob = customerToken("bob@test.com");
        addToCart(alice, cleanCode, 1);
        getAs(bob, "/api/v1/cart").andExpect(jsonPath("$.items", hasSize(0)));
        getAs(alice, "/api/v1/cart").andExpect(jsonPath("$.items", hasSize(1)));
    }
}
