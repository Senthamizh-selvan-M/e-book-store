package com.ebookstore.entity;

import com.ebookstore.enums.RewardTransactionType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/**
 * Ledger entry of a gift-point account. The unique (order, type) constraint guarantees that an order can be
 * redeemed once and restored once, which prevents duplicate redemption at database level.
 */
@Entity
@Table(name = "gift_point_transactions",
        uniqueConstraints = @UniqueConstraint(name = "uk_gift_tx_order_type", columnNames = {"order_id", "type"}),
        indexes = @Index(name = "idx_gift_tx_account", columnList = "account_id"))
@Getter
@Setter
public class GiftPointTransaction extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private GiftPointAccount account;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id")
    private Order order;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private RewardTransactionType type;

    /** Signed change: negative for REDEEM, positive for BONUS and RESTORE. */
    @Column(name = "points", nullable = false)
    private int points;

    @Column(name = "balance_after", nullable = false)
    private int balanceAfter;

    @Column(name = "description", length = 200)
    private String description;
}
