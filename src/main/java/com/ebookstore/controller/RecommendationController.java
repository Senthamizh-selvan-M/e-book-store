package com.ebookstore.controller;

import com.ebookstore.dto.response.RecommendationResponse;
import com.ebookstore.security.AuthenticatedUser;
import com.ebookstore.service.RecommendationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/recommendations")
@Tag(name = "Recommendations", description = "Recommendations from purchase history")
@Validated
public class RecommendationController {

    private final RecommendationService recommendationService;

    public RecommendationController(RecommendationService recommendationService) {
        this.recommendationService = recommendationService;
    }

    @Operation(summary = "Books recommended from the customer's order history",
            description = "Deterministic scoring by purchased categories, authors and publishers. Excludes out-of-stock, "
                    + "already purchased and in-cart books. Customers without history receive popular books.")
    @GetMapping
    public List<RecommendationResponse> getRecommendations(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Parameter(description = "Maximum number of recommendations (1-50)")
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit) {
        return recommendationService.getRecommendations(user.id(), limit);
    }
}
