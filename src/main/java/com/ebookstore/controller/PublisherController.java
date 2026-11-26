package com.ebookstore.controller;

import com.ebookstore.dto.response.PublisherResponse;
import com.ebookstore.service.PublisherService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/publishers")
@Tag(name = "Publishers", description = "Publishers / brands")
@SecurityRequirements
public class PublisherController {

    private final PublisherService publisherService;

    public PublisherController(PublisherService publisherService) {
        this.publisherService = publisherService;
    }

    @Operation(summary = "List publishers")
    @GetMapping
    public List<PublisherResponse> getPublishers() {
        return publisherService.getAll();
    }

    @Operation(summary = "Get a publisher")
    @GetMapping("/{id}")
    public PublisherResponse getPublisher(@PathVariable UUID id) {
        return publisherService.getById(id);
    }
}
