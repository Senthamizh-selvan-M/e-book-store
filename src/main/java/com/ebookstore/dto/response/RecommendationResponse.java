package com.ebookstore.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record RecommendationResponse(BookResponse book, BigDecimal score, List<String> reasons) {
}
