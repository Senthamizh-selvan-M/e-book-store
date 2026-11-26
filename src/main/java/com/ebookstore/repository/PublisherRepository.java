package com.ebookstore.repository;

import com.ebookstore.entity.Publisher;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PublisherRepository extends JpaRepository<Publisher, UUID> {

    Optional<Publisher> findByNameIgnoreCase(String name);

    List<Publisher> findAllByOrderByNameAsc();
}
