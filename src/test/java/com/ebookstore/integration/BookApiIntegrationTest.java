package com.ebookstore.integration;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

/** Catalogue endpoints are public (no token required). */
class BookApiIntegrationTest extends AbstractIntegrationTest {

    @Test
    void listsBooksWithPagination() throws Exception {
        mockMvc.perform(get("/api/v1/books?size=2&page=0&sortBy=title"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].title").value("Clean Code"))
                .andExpect(jsonPath("$.first").value(true));
        mockMvc.perform(get("/api/v1/books?size=2&page=1&sortBy=title"))
                .andExpect(jsonPath("$.content[0].title").value("Refactoring"))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void getBookByIdIncludesDeliveryDateAndDetails() throws Exception {
        mockMvc.perform(get("/api/v1/books/" + cleanCode.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Clean Code"))
                .andExpect(jsonPath("$.isbn").value("9780132350884"))
                .andExpect(jsonPath("$.price").value(30.00))
                .andExpect(jsonPath("$.inStock").value(true))
                .andExpect(jsonPath("$.categoryName").value("Programming"))
                .andExpect(jsonPath("$.publisherName").value("Pearson"))
                .andExpect(jsonPath("$.estimatedDeliveryDate").isNotEmpty())
                .andExpect(jsonPath("$.description").value("Description of Clean Code"));
    }

    @Test
    void unknownBookIs404AndMalformedIdIs400() throws Exception {
        mockMvc.perform(get("/api/v1/books/" + java.util.UUID.randomUUID())).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/books/abc")).andExpect(status().isBadRequest());
    }

    @Test
    void searchByTitleAuthorIsbnAndKeyword() throws Exception {
        mockMvc.perform(get("/api/v1/books/search?title=clean")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].title", contains("Clean Code")));
        mockMvc.perform(get("/api/v1/books/search?author=fowler"))
                .andExpect(jsonPath("$.content[*].title", contains("Refactoring")));
        mockMvc.perform(get("/api/v1/books/search?isbn=9780441013593"))
                .andExpect(jsonPath("$.content[*].title", contains("Dune")));
        mockMvc.perform(get("/api/v1/books/search?keyword=herbert"))
                .andExpect(jsonPath("$.content[*].title", contains("Dune")));
        mockMvc.perform(get("/api/v1/books/search?keyword=description of refactoring"))
                .andExpect(jsonPath("$.content[*].title", contains("Refactoring")));
        mockMvc.perform(get("/api/v1/books/search?keyword=zzzz-no-match"))
                .andExpect(jsonPath("$.content", hasSize(0)));
    }

    @Test
    void filtersByPriceRangeCategoryPublisherAndStock() throws Exception {
        mockMvc.perform(get("/api/v1/books?minPrice=25&maxPrice=40"))
                .andExpect(jsonPath("$.content[*].title", contains("Clean Code")));
        mockMvc.perform(get("/api/v1/books?categoryId=" + fiction.getId() + "&sortBy=title"))
                .andExpect(jsonPath("$.content[*].title", contains("Dune", "Sold Out Novel")));
        mockMvc.perform(get("/api/v1/books?publisherId=" + pearson.getId() + "&sortBy=price&direction=desc"))
                .andExpect(jsonPath("$.content[*].title", contains("Refactoring", "Clean Code")));
        mockMvc.perform(get("/api/v1/books?inStock=true"))
                .andExpect(jsonPath("$.content", hasSize(3)))
                .andExpect(jsonPath("$.content[*].inStock", everyItem(org.hamcrest.Matchers.is(true))));
        mockMvc.perform(get("/api/v1/books?inStock=false"))
                .andExpect(jsonPath("$.content[*].title", contains("Sold Out Novel")));
    }

    @Test
    void sortsByPriceTitleRatingAndPopularity() throws Exception {
        mockMvc.perform(get("/api/v1/books?sortBy=price&direction=asc"))
                .andExpect(jsonPath("$.content[0].title").value("Sold Out Novel"))
                .andExpect(jsonPath("$.content[3].title").value("Refactoring"));
        mockMvc.perform(get("/api/v1/books?sortBy=rating&direction=desc"))
                .andExpect(jsonPath("$.content[0].title").value("Dune"));
        mockMvc.perform(get("/api/v1/books?sortBy=title&direction=desc"))
                .andExpect(jsonPath("$.content[0].title").value("Sold Out Novel"));
        mockMvc.perform(get("/api/v1/books?sortBy=popularity&direction=desc")).andExpect(status().isOk());
    }

    @Test
    void invalidCatalogueParametersAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/books?sortBy=colour")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/books?size=1000")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/books?page=-1")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/books?minPrice=-5")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/books?minPrice=50&maxPrice=10")).andExpect(status().isBadRequest());
    }

    @Test
    void browseByCategoryAndPublisher() throws Exception {
        mockMvc.perform(get("/api/v1/books/category/" + programming.getId()))
                .andExpect(jsonPath("$.content[*].title", contains("Clean Code", "Refactoring")));
        mockMvc.perform(get("/api/v1/books/publisher/" + penguin.getId() + "?inStock=true"))
                .andExpect(jsonPath("$.content[*].title", contains("Dune")));
        mockMvc.perform(get("/api/v1/books/category/" + java.util.UUID.randomUUID()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/books/publisher/" + java.util.UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void relatedBooksComeFromSameAuthorOrCategoryAndSkipOutOfStock() throws Exception {
        mockMvc.perform(get("/api/v1/books/" + cleanCode.getId() + "/related"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title", hasItem("Refactoring")))
                .andExpect(jsonPath("$[*].title", org.hamcrest.Matchers.not(hasItem("Clean Code"))));
        mockMvc.perform(get("/api/v1/books/" + dune.getId() + "/related"))
                .andExpect(jsonPath("$[*].title", org.hamcrest.Matchers.not(hasItem("Sold Out Novel"))));
        mockMvc.perform(get("/api/v1/books/" + cleanCode.getId() + "/related?limit=0"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/books/" + cleanCode.getId() + "/related?limit=1"))
                .andExpect(jsonPath("$", hasSize(lessThanOrEqualTo(1))));
    }

    @Test
    void explicitRelatedBooksAreListedFirst() throws Exception {
        tx.executeWithoutResult(s -> {
            var b = bookRepository.findById(cleanCode.getId()).orElseThrow();
            b.getRelatedBooks().add(bookRepository.findById(dune.getId()).orElseThrow());
        });
        mockMvc.perform(get("/api/v1/books/" + cleanCode.getId() + "/related"))
                .andExpect(jsonPath("$[0].title").value("Dune"))
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(2))));
    }

    @Test
    void categoriesAndPublishersArePublic() throws Exception {
        mockMvc.perform(get("/api/v1/categories")).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", contains("Fiction", "Programming")));
        mockMvc.perform(get("/api/v1/categories/" + fiction.getId())).andExpect(jsonPath("$.name").value("Fiction"));
        mockMvc.perform(get("/api/v1/categories/" + java.util.UUID.randomUUID())).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/publishers")).andExpect(jsonPath("$[*].name", org.hamcrest.Matchers.containsInAnyOrder("Pearson", "Penguin")));
        mockMvc.perform(get("/api/v1/publishers/" + pearson.getId())).andExpect(jsonPath("$.name").value("Pearson"));
        mockMvc.perform(get("/api/v1/publishers/" + java.util.UUID.randomUUID())).andExpect(status().isNotFound());
    }
}
