package com.ebookstore.service.impl;

import com.ebookstore.dto.response.CategoryResponse;
import com.ebookstore.exception.ResourceNotFoundException;
import com.ebookstore.mapper.CatalogMapper;
import com.ebookstore.repository.CategoryRepository;
import com.ebookstore.service.CategoryService;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CategoryServiceImpl implements CategoryService {

    private final CategoryRepository categoryRepository;
    private final CatalogMapper mapper;

    public CategoryServiceImpl(CategoryRepository categoryRepository, CatalogMapper mapper) {
        this.categoryRepository = categoryRepository;
        this.mapper = mapper;
    }

    @Override
    public List<CategoryResponse> getAll() {
        return categoryRepository.findAllByOrderByNameAsc().stream().map(mapper::toResponse).toList();
    }

    @Override
    public CategoryResponse getById(UUID id) {
        return categoryRepository.findById(id).map(mapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
    }
}
