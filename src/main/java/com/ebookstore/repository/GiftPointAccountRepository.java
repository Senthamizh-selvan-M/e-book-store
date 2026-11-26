package com.ebookstore.repository;

import com.ebookstore.entity.GiftPointAccount;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GiftPointAccountRepository extends JpaRepository<GiftPointAccount, UUID> {

    Optional<GiftPointAccount> findByUserId(UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from GiftPointAccount a where a.user.id = :userId")
    Optional<GiftPointAccount> findByUserIdForUpdate(@Param("userId") UUID userId);
}
