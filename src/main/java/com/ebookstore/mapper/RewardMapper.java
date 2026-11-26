package com.ebookstore.mapper;

import com.ebookstore.dto.response.RewardTransactionResponse;
import com.ebookstore.entity.GiftPointTransaction;
import org.springframework.stereotype.Component;

@Component
public class RewardMapper {

    public RewardTransactionResponse toResponse(GiftPointTransaction t) {
        return new RewardTransactionResponse(t.getId(), t.getType(), t.getPoints(), t.getBalanceAfter(),
                t.getOrder() == null ? null : t.getOrder().getOrderNumber(), t.getDescription(), t.getCreatedAt());
    }
}
