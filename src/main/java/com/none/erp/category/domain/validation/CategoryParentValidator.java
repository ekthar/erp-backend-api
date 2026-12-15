package com.none.erp.category.domain.validation;

import com.none.erp.category.domain.exception.CategoryExceptions;
import com.none.erp.category.domain.model.Category;
import com.none.erp.category.domain.repository.CategoryRepository;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

@Component
public class CategoryParentValidator {

    private final CategoryRepository repository;

    public CategoryParentValidator(CategoryRepository repository) {
        this.repository = repository;
    }

    public void validate(Long parentId, Long organizationId, Long categoryId) {
        if (parentId == null) {
            return;
        }
        if (categoryId != null && categoryId.equals(parentId)) {
            throw new CategoryExceptions.SelfParent();
        }
        if (!repository.existsByIdAndOrganizationId(parentId, organizationId)) {
            throw new CategoryExceptions.InvalidParent(parentId);
        }
        if (categoryId == null) {
            return;
        }
        Long cursor = parentId;
        Set<Long> visited = new HashSet<>();
        while (cursor != null) {
            if (cursor.equals(categoryId)) {
                throw new CategoryExceptions.Cycle();
            }
            if (!visited.add(cursor)) {
                return;
            }
            Category parent = repository.findByIdAndOrganizationId(cursor, organizationId).orElse(null);
            cursor = parent == null ? null : parent.getParentId();
        }
    }
}
