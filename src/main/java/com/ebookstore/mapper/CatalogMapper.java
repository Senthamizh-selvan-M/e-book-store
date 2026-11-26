package com.ebookstore.mapper;

import com.ebookstore.dto.response.CategoryResponse;
import com.ebookstore.dto.response.PublisherResponse;
import com.ebookstore.entity.Category;
import com.ebookstore.entity.Publisher;
import org.springframework.stereotype.Component;

@Component
public class CatalogMapper {

    public CategoryResponse toResponse(Category c) {
        return new CategoryResponse(c.getId(), c.getName(), c.getDescription());
    }

    public PublisherResponse toResponse(Publisher p) {
        return new PublisherResponse(p.getId(), p.getName(), p.getDescription(), p.getWebsite());
    }
}
