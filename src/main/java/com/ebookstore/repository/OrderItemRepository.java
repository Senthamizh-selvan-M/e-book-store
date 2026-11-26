package com.ebookstore.repository;

import com.ebookstore.entity.OrderItem;
import com.ebookstore.enums.OrderStatus;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderItemRepository extends JpaRepository<OrderItem, UUID> {

    @Query("select new com.ebookstore.repository.PurchasedBookStat(oi.book.id, sum(oi.quantity), max(o.placedAt)) "
            + "from OrderItem oi join oi.order o "
            + "where o.user.id = :userId and o.status in :statuses "
            + "group by oi.book.id order by max(o.placedAt) desc")
    List<PurchasedBookStat> findPurchasedBookStats(@Param("userId") UUID userId,
                                                   @Param("statuses") Collection<OrderStatus> statuses);

    @Query("select oi from OrderItem oi join fetch oi.book b join fetch b.category join fetch b.publisher "
            + "join oi.order o where o.user.id = :userId and o.status in :statuses")
    List<OrderItem> findPurchasedItemsWithBooks(@Param("userId") UUID userId,
                                                @Param("statuses") Collection<OrderStatus> statuses);
}
