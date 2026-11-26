package com.ebookstore.repository;

import com.ebookstore.entity.GiftPointTransaction;
import com.ebookstore.enums.RewardTransactionType;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GiftPointTransactionRepository extends JpaRepository<GiftPointTransaction, UUID> {

    Page<GiftPointTransaction> findByAccountId(UUID accountId, Pageable pageable);

    boolean existsByOrderIdAndType(UUID orderId, RewardTransactionType type);
}
