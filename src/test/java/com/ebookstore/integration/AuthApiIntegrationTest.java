package com.ebookstore.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ebookstore.entity.User;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class AuthApiIntegrationTest extends AbstractIntegrationTest {

    private Map<String, Object> registration(String email) {
        return Map.of("email", email, "password", PASSWORD, "firstName", "Jane", "lastName", "Doe",
                "phone", "+1-555-0100");
    }

    private org.springframework.test.web.servlet.ResultActions register(Map<String, Object> body) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    @Test
    void registrationCreatesCustomerWithHashedPasswordCartAndWelcomePoints() throws Exception {
        register(registration("jane@test.com")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.email").value("jane@test.com"))
                .andExpect(jsonPath("$.user.roles[0]").value("CUSTOMER"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.user.password").doesNotExist());

        User saved = userRepository.findByEmailIgnoreCase("jane@test.com").orElseThrow();
        assertThat(saved.getPasswordHash()).startsWith("$2").isNotEqualTo(PASSWORD);
        assertThat(jdbc.queryForObject("select count(*) from carts", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select balance from gift_point_accounts", Integer.class)).isEqualTo(100);
    }

    @Test
    void duplicateRegistrationIsRejectedCaseInsensitively() throws Exception {
        register(registration("jane@test.com")).andExpect(status().isCreated());
        register(registration("JANE@test.com")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.path").value("/api/v1/auth/register"));
        assertThat(userRepository.count()).isEqualTo(1);
    }

    @Test
    void invalidRegistrationReturnsFieldErrors() throws Exception {
        register(Map.of("email", "not-an-email", "password", "short", "firstName", "", "lastName", "Doe"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(3)));
    }

    @Test
    void loginReturnsUsableJwt() throws Exception {
        createUser("login@test.com", com.ebookstore.enums.RoleName.CUSTOMER);
        String token = loginToken("login@test.com");
        getAs(token, "/api/v1/users/profile").andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("login@test.com"));
    }

    @Test
    void invalidLoginGivesGenericUnauthorizedMessage() throws Exception {
        createUser("login@test.com", com.ebookstore.enums.RoleName.CUSTOMER);
        String wrongPassword = objectMapper.writeValueAsString(Map.of("email", "login@test.com", "password", "Nope1234!"));
        String unknownUser = objectMapper.writeValueAsString(Map.of("email", "ghost@test.com", "password", "Nope1234!"));

        String m1 = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(wrongPassword))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        String m2 = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(unknownUser))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();

        // Same message for both cases: no user enumeration.
        assertThat(objectMapper.readTree(m1).get("message")).isEqualTo(objectMapper.readTree(m2).get("message"));
    }

    @Test
    void loginRequiresBothFields() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void profileCanBeReadAndUpdated() throws Exception {
        String token = customerToken("p@test.com");
        send(put("/api/v1/users/profile"), token, Map.of("firstName", "Pat", "lastName", "Lee", "phone", "999"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.firstName").value("Pat"));
        getAs(token, "/api/v1/users/profile").andExpect(jsonPath("$.lastName").value("Lee"))
                .andExpect(jsonPath("$.phone").value("999"));
        send(put("/api/v1/users/profile"), token, Map.of("firstName", "", "lastName", "Lee"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void errorBodiesDoNotLeakInternals() throws Exception {
        String token = customerToken("p@test.com");
        String body = getAs(token, "/api/v1/books/not-a-uuid").andExpect(status().isBadRequest()).andReturn()
                .getResponse().getContentAsString();
        assertThat(body).doesNotContain("Exception").doesNotContain("at com.");
        getAs(token, "/api/v1/profile-missing").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errors").doesNotExist());
        mockMvc.perform(get("/api/v1/books")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].title", not(hasItem("nothing"))));
    }
}
