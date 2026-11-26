package com.ebookstore.service;

import com.ebookstore.dto.response.PublisherResponse;
import java.util.List;
import java.util.UUID;

public interface PublisherService {

    List<PublisherResponse> getAll();

    PublisherResponse getById(UUID id);
}
