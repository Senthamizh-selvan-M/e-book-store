package com.ebookstore.service.impl;

import com.ebookstore.dto.response.PublisherResponse;
import com.ebookstore.exception.ResourceNotFoundException;
import com.ebookstore.mapper.CatalogMapper;
import com.ebookstore.repository.PublisherRepository;
import com.ebookstore.service.PublisherService;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class PublisherServiceImpl implements PublisherService {

    private final PublisherRepository publisherRepository;
    private final CatalogMapper mapper;

    public PublisherServiceImpl(PublisherRepository publisherRepository, CatalogMapper mapper) {
        this.publisherRepository = publisherRepository;
        this.mapper = mapper;
    }

    @Override
    public List<PublisherResponse> getAll() {
        return publisherRepository.findAllByOrderByNameAsc().stream().map(mapper::toResponse).toList();
    }

    @Override
    public PublisherResponse getById(UUID id) {
        return publisherRepository.findById(id).map(mapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Publisher not found"));
    }
}
