package com.ebookstore.enums;

public enum RewardTransactionType {
    /** Points granted (welcome / promotional bonus). */
    BONUS,
    /** Points spent on an order. */
    REDEEM,
    /** Points returned after an eligible order cancellation. */
    RESTORE
}
