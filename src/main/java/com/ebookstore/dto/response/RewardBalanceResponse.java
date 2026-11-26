package com.ebookstore.dto.response;

import java.math.BigDecimal;

public record RewardBalanceResponse(int balance, BigDecimal pointValue, BigDecimal balanceValue) {
}
