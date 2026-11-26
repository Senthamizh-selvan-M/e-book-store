package com.ebookstore.service;

import com.ebookstore.dto.response.RecommendationResponse;
import java.util.List;
import java.util.UUID;

public interface RecommendationService {

    List<RecommendationResponse> getRecommendations(UUID userId, int limit);
}
