package com.ebookstore.repository;

import com.ebookstore.entity.Book;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookRepository extends JpaRepository<Book, UUID>, JpaSpecificationExecutor<Book> {

    Optional<Book> findByIsbn(String isbn);

    boolean existsByIsbn(String isbn);

    /**
     * Loads books with a pessimistic write lock, ordered by id so that concurrent checkouts lock rows
     * in the same order (prevents deadlocks and overselling).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Book b where b.id in :ids order by b.id")
    List<Book> findAllByIdForUpdate(@Param("ids") Collection<UUID> ids);

    @Query("select b from Book b where b.id <> :bookId and b.author = :author and b.stockQuantity > 0 "
            + "order by b.rating desc, b.soldCount desc")
    List<Book> findSameAuthorInStock(@Param("bookId") UUID bookId, @Param("author") String author, Pageable pageable);

    @Query("select b from Book b where b.id <> :bookId and b.category.id = :categoryId and b.stockQuantity > 0 "
            + "order by b.rating desc, b.soldCount desc")
    List<Book> findSameCategoryInStock(@Param("bookId") UUID bookId, @Param("categoryId") UUID categoryId,
                                       Pageable pageable);

    /** Candidates for recommendations: in stock, not excluded, sharing category, author or publisher. */
    @Query("select b from Book b join fetch b.category join fetch b.publisher "
            + "where b.stockQuantity > 0 and b.id not in :excludedIds "
            + "and (b.category.id in :categoryIds or b.author in :authors or b.publisher.id in :publisherIds)")
    List<Book> findRecommendationCandidates(@Param("excludedIds") Collection<UUID> excludedIds,
                                            @Param("categoryIds") Collection<UUID> categoryIds,
                                            @Param("authors") Collection<String> authors,
                                            @Param("publisherIds") Collection<UUID> publisherIds);
}
