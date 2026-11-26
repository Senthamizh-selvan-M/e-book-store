package com.ebookstore.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ebookstore.entity.User;
import com.ebookstore.enums.RoleName;
import com.ebookstore.security.JwtService;
import com.ebookstore.testsupport.TestData;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class SecurityIntegrationTest extends AbstractIntegrationTest {

    private static final SecretKey TEST_KEY =
            Keys.hmacShaKeyFor("test-secret-test-secret-test-secret-0123456789".getBytes(StandardCharsets.UTF_8));

    @Autowired JwtService jwtService;

    private static final String[][] PROTECTED = {
            {"GET", "/api/v1/users/profile"}, {"GET", "/api/v1/cart"}, {"GET", "/api/v1/orders"},
            {"GET", "/api/v1/addresses"}, {"GET", "/api/v1/rewards/balance"}, {"GET", "/api/v1/rewards/transactions"},
            {"GET", "/api/v1/recommendations"}, {"POST", "/api/v1/orders/checkout"},
            {"POST", "/api/v1/payments/initiate"}, {"POST", "/api/v1/rewards/redeem"},
            {"DELETE", "/api/v1/cart"}, {"POST", "/api/v1/cart/items"}
    };

    private MockHttpServletRequestBuilder request(String method, String url) {
        return switch (method) {
            case "POST" -> post(url).contentType("application/json").content("{}");
            case "DELETE" -> delete(url);
            default -> get(url);
        };
    }

    private String token(String issuer, UUID subject, SecretKey key, Instant issuedAt, Instant expiry) {
        return Jwts.builder().issuer(issuer).subject(subject.toString()).claim("roles", List.of("CUSTOMER"))
                .issuedAt(Date.from(issuedAt)).expiration(Date.from(expiry)).signWith(key).compact();
    }

    @Test
    void protectedEndpointsRejectAnonymousRequestsWithJson401() throws Exception {
        for (String[] endpoint : PROTECTED) {
            mockMvc.perform(request(endpoint[0], endpoint[1])).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.status").value(401))
                    .andExpect(jsonPath("$.error").value("Unauthorized"))
                    .andExpect(jsonPath("$.path").value(endpoint[1]));
        }
    }

    @Test
    void malformedAndTamperedTokensAreRejected() throws Exception {
        String valid = customerToken("a@test.com");
        for (String bad : new String[] {"garbage", "a.b.c", valid + "x",
                valid.substring(0, valid.length() - 5) + "AAAAA"}) {
            getAs(bad, "/api/v1/cart").andExpect(status().isUnauthorized());
        }
        mockMvc.perform(get("/api/v1/cart").header("Authorization", "Basic abc")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/cart").header("Authorization", "Bearer ")).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() throws Exception {
        User user = createUser("a@test.com", RoleName.CUSTOMER);
        SecretKey other = Keys.hmacShaKeyFor(
                "another-secret-another-secret-another-secret".getBytes(StandardCharsets.UTF_8));
        String forged = token("ebookstore-backend", user.getId(), other, Instant.now(),
                Instant.now().plusSeconds(600));
        getAs(forged, "/api/v1/cart").andExpect(status().isUnauthorized());
    }

    @Test
    void expiredTokenIsRejected() throws Exception {
        User user = createUser("a@test.com", RoleName.CUSTOMER);
        String expired = token("ebookstore-backend", user.getId(), TEST_KEY, Instant.now().minusSeconds(7200),
                Instant.now().minusSeconds(3600));
        getAs(expired, "/api/v1/cart").andExpect(status().isUnauthorized());
    }

    @Test
    void tokenWithWrongIssuerIsRejected() throws Exception {
        User user = createUser("a@test.com", RoleName.CUSTOMER);
        String wrongIssuer = token("someone-else", user.getId(), TEST_KEY, Instant.now(),
                Instant.now().plusSeconds(600));
        getAs(wrongIssuer, "/api/v1/cart").andExpect(status().isUnauthorized());
    }

    @Test
    void validTokenForNonExistingUserCannotReadProfile() throws Exception {
        String ghost = token("ebookstore-backend", UUID.randomUUID(), TEST_KEY, Instant.now(),
                Instant.now().plusSeconds(600));
        getAs(ghost, "/api/v1/users/profile").andExpect(status().isNotFound());
    }

    @Test
    void generatedTokenCarriesIdentityAndValidates() {
        User user = TestData.user("x@test.com", RoleName.ADMIN);
        var parsed = jwtService.parse(jwtService.generateToken(user));
        assertThat(parsed.id()).isEqualTo(user.getId());
    }

    @Test
    void adminCannotUseCustomerEndpointsAndCustomerCannotUseAdminEndpoints() throws Exception {
        String admin = adminToken();
        String customer = customerToken("a@test.com");

        getAs(admin, "/api/v1/cart").andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403));
        getAs(admin, "/api/v1/orders").andExpect(status().isForbidden());
        getAs(admin, "/api/v1/rewards/balance").andExpect(status().isForbidden());

        send(patch("/api/v1/admin/orders/" + UUID.randomUUID() + "/status"), customer, Map.of("status", "PROCESSING"))
                .andExpect(status().isForbidden());
        send(patch("/api/v1/admin/orders/" + UUID.randomUUID() + "/status"), admin, Map.of("status", "PROCESSING"))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/v1/admin/orders/" + UUID.randomUUID() + "/status")
                .contentType("application/json").content("{\"status\":\"PROCESSING\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminCanReadOwnProfile() throws Exception {
        getAs(adminToken(), "/api/v1/users/profile").andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0]").value("ADMIN"));
    }

    @Test
    void customerCannotReadAnotherCustomersCartOrdersOrAddresses() throws Exception {
        String alice = customerToken("alice@test.com");
        String bob = customerToken("bob@test.com");
        addToCart(alice, cleanCode, 1);
        String address = createAddress(alice);
        String order = checkout(alice, address, null);

        getAs(bob, "/api/v1/cart").andExpect(jsonPath("$.items.length()").value(0));
        getAs(bob, "/api/v1/addresses").andExpect(jsonPath("$.length()").value(0));
        getAs(bob, "/api/v1/orders/" + order).andExpect(status().isNotFound());
        send(put("/api/v1/addresses/" + address), bob, Map.of("fullName", "x")).andExpect(status().isBadRequest());
    }

    @Test
    void catalogueAndAuthEndpointsArePublic() throws Exception {
        mockMvc.perform(get("/api/v1/books")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/categories")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/publishers")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/login").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void catalogueCannotBeModifiedThroughTheApi() throws Exception {
        String admin = adminToken();
        send(post("/api/v1/books"), admin, Map.of("title", "x")).andExpect(status().is4xxClientError());
        send(delete("/api/v1/books/" + cleanCode.getId()), admin, null).andExpect(status().is4xxClientError());
        getAs(admin, "/api/v1/books/" + cleanCode.getId()).andExpect(status().isOk());
    }

    @Test
    void securityHeadersArePresent() throws Exception {
        mockMvc.perform(get("/api/v1/books")).andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }
}
