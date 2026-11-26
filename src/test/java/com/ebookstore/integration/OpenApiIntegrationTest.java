package com.ebookstore.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/** Swagger/OpenAPI must be public, and the generated spec must stay in sync with the controllers. */
class OpenApiIntegrationTest extends AbstractIntegrationTest {

    private static final Set<String> EXPECTED_OPERATIONS = Set.of(
            "POST /api/v1/auth/register", "POST /api/v1/auth/login",
            "GET /api/v1/users/profile", "PUT /api/v1/users/profile",
            "GET /api/v1/books", "GET /api/v1/books/{id}", "GET /api/v1/books/search",
            "GET /api/v1/books/category/{categoryId}", "GET /api/v1/books/publisher/{publisherId}",
            "GET /api/v1/books/{id}/related",
            "GET /api/v1/categories", "GET /api/v1/categories/{id}",
            "GET /api/v1/publishers", "GET /api/v1/publishers/{id}",
            "GET /api/v1/cart", "POST /api/v1/cart/items", "PUT /api/v1/cart/items/{bookId}",
            "DELETE /api/v1/cart/items/{bookId}", "DELETE /api/v1/cart",
            "POST /api/v1/orders/checkout", "GET /api/v1/orders", "GET /api/v1/orders/{orderId}",
            "POST /api/v1/orders/{orderId}/cancel", "POST /api/v1/orders/{orderId}/buy-again",
            "GET /api/v1/orders/previous-purchases",
            "GET /api/v1/addresses", "POST /api/v1/addresses", "PUT /api/v1/addresses/{addressId}",
            "DELETE /api/v1/addresses/{addressId}",
            "POST /api/v1/payments/initiate", "GET /api/v1/payments/{paymentId}",
            "GET /api/v1/rewards/balance", "GET /api/v1/rewards/transactions", "POST /api/v1/rewards/redeem",
            "GET /api/v1/recommendations",
            "PATCH /api/v1/admin/orders/{orderId}/status");

    @Test
    void swaggerUiAndApiDocsArePublic() throws Exception {
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Swagger UI")));
    }

    @Test
    void infoAndBearerSecurityAreConfigured() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.info.title").value("E-Bookstore API"))
                .andExpect(jsonPath("$.info.version").value("1.0"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat").value("JWT"));
    }

    @Test
    void generatedSpecContainsExactlyTheExpectedOperations() throws Exception {
        JsonNode paths = objectMapper.readTree(mockMvc.perform(get("/v3/api-docs")).andReturn().getResponse()
                .getContentAsString()).get("paths");
        Set<String> actual = new TreeSet<>();
        paths.fields().forEachRemaining(p -> p.getValue().fieldNames()
                .forEachRemaining(m -> actual.add(m.toUpperCase() + " " + p.getKey())));
        assertThat(actual).containsExactlyInAnyOrderElementsOf(EXPECTED_OPERATIONS);
    }

    @Test
    void everyOperationHasATagSummaryAndResponses() throws Exception {
        JsonNode paths = objectMapper.readTree(mockMvc.perform(get("/v3/api-docs")).andReturn().getResponse()
                .getContentAsString()).get("paths");
        paths.fields().forEachRemaining(p -> p.getValue().fields().forEachRemaining(m -> {
            JsonNode op = m.getValue();
            String id = m.getKey() + " " + p.getKey();
            assertThat(op.path("tags")).as(id + " tags").isNotEmpty();
            assertThat(op.path("summary").asText()).as(id + " summary").isNotBlank();
            assertThat(op.path("responses")).as(id + " responses").isNotEmpty();
        }));
    }

    @Test
    void handwrittenSpecFileDocumentsTheSameOperations() throws Exception {
        String yaml = java.nio.file.Files.readString(java.nio.file.Path.of("docs/openapi.yaml"));
        JsonNode paths = new com.fasterxml.jackson.dataformat.yaml.YAMLMapper().readTree(yaml).get("paths");
        Set<String> documented = new TreeSet<>();
        paths.fields().forEachRemaining(p -> p.getValue().fieldNames().forEachRemaining(m -> {
            if (Set.of("get", "post", "put", "delete", "patch").contains(m)) {
                documented.add(m.toUpperCase() + " " + p.getKey());
            }
        }));
        assertThat(documented).containsExactlyInAnyOrderElementsOf(EXPECTED_OPERATIONS);
    }
}
