package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.CategoryRequest;
import com.eduoliva.portfolioapi.dto.CategoryResponse;
import com.eduoliva.portfolioapi.entity.Category;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class CategoryService {

    private final CategoryRepository categoryRepository;

    @Transactional(readOnly = true)
    public List<CategoryResponse> findAll(TransactionType type) {
        List<Category> categories = type != null
                ? categoryRepository.findByTypeOrderByNameAsc(type)
                : categoryRepository.findAllByOrderByTypeAscNameAsc();
        return categories.stream().map(CategoryResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public CategoryResponse findById(Long id) {
        return CategoryResponse.from(getEntity(id));
    }

    public CategoryResponse create(CategoryRequest request) {
        if (categoryRepository.existsByNameIgnoreCaseAndType(request.name(), request.type())) {
            throw new BusinessException("Ya existe la categoria " + request.name() + " de tipo " + request.type());
        }
        Category category = new Category();
        apply(category, request);
        return CategoryResponse.from(categoryRepository.save(category));
    }

    public CategoryResponse update(Long id, CategoryRequest request) {
        Category category = getEntity(id);
        if (categoryRepository.existsByNameIgnoreCaseAndTypeAndIdNot(request.name(), request.type(), id)) {
            throw new BusinessException("Ya existe la categoria " + request.name() + " de tipo " + request.type());
        }
        apply(category, request);
        return CategoryResponse.from(category);
    }

    public void delete(Long id) {
        categoryRepository.delete(getEntity(id));
    }

    Category getEntity(Long id) {
        return categoryRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Categoria", id));
    }

    private void apply(Category category, CategoryRequest request) {
        category.setName(request.name().trim());
        category.setType(request.type());
        category.setIcon(request.icon());
        category.setDescription(request.description());
    }
}
