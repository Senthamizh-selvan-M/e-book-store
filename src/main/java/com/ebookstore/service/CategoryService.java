package com.ebookstore.service;

import com.ebookstore.dto.response.CategoryResponse;
import java.util.List;
import java.util.UUID;

public interface CategoryService {

    List<CategoryResponse> getAll();

    CategoryResponse getById(UUID id);
}
