package com.none.erp.category.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.category.application.dto.CategoryDto;
import com.none.erp.category.domain.exception.CategoryExceptions;
import com.none.erp.category.domain.model.Category;
import com.none.erp.category.domain.repository.CategoryRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;

@Service
public class CategoryService {
    private static final int MAX_PAGE_SIZE = 100;
    private final CategoryRepository repository;
    private final AuditLogWriter audit;
    private final ObjectMapper objectMapper;

    public CategoryService(CategoryRepository repository, AuditLogWriter audit, ObjectMapper objectMapper) {
        this.repository = repository; this.audit = audit; this.objectMapper = objectMapper;
    }
    @Transactional
    public CategoryDto.CategoryResponse create(CategoryDto.CreateCategoryRequest request) {
        Long org = organizationId();
        String code = required(request.code()).toUpperCase(Locale.ROOT);
        if (repository.existsByCodeAndOrganizationId(code, org)) throw new CategoryExceptions.AlreadyExists(code);
        validateParent(request.parentId(), org, null);
        OffsetDateTime now = OffsetDateTime.now();
        Category saved = repository.create(new Category(null, org, request.parentId(), code, required(request.name()), true, 0L, now, now, userId(), userId()));
        audit.write(org, userId(), "PRODUCT_CATEGORY", saved.getId(), "CREATE", null, json(saved));
        return response(saved);
    }
    @Transactional(readOnly = true)
    public CategoryDto.CategoryResponse get(Long id) {
        return response(repository.findByIdAndOrganizationId(id, effectiveOrganizationId()).orElseThrow(() -> new CategoryExceptions.NotFound(id)));
    }
    @Transactional(readOnly = true)
    public PageResponse<CategoryDto.CategoryResponse> list(int page, int size, String search) {
        validatePage(page, size); Long org = effectiveOrganizationId();
        long total = repository.countByOrganizationId(org, search);
        List<CategoryDto.CategoryResponse> content = repository.findAllByOrganizationId(org, size, page * size, search).stream().map(this::response).toList();
        return PageResponse.of(content, page, size, total);
    }
    @Transactional
    public CategoryDto.CategoryResponse update(Long id, CategoryDto.UpdateCategoryRequest request) {
        Long org = organizationId(); Category existing = repository.findByIdAndOrganizationId(id, org).orElseThrow(() -> new CategoryExceptions.NotFound(id));
        validateParent(request.parentId(), org, id);
        Category changed = new Category(id, org, request.parentId(), existing.getCode(), required(request.name()), request.isActive(), existing.getVersion(), existing.getCreatedAt(), OffsetDateTime.now(), existing.getCreatedBy(), userId());
        Category saved = repository.update(changed, request.expectedVersion()).orElseThrow(() -> new CategoryExceptions.VersionConflict(id));
        audit.write(org, userId(), "PRODUCT_CATEGORY", id, "UPDATE", json(existing), json(saved));
        return response(saved);
    }
    private void validateParent(Long parentId, Long org, Long categoryId) {
        if (parentId == null) return;
        if (categoryId != null && categoryId.equals(parentId)) throw new CategoryExceptions.SelfParent();
        if (!repository.existsByIdAndOrganizationId(parentId, org)) throw new CategoryExceptions.InvalidParent(parentId);
        if (categoryId == null) return;
        Long cursor = parentId;
        Set<Long> visited = new HashSet<>();
        while (cursor != null) {
            if (cursor.equals(categoryId)) throw new CategoryExceptions.Cycle();
            if (!visited.add(cursor)) return;
            Category parent = repository.findByIdAndOrganizationId(cursor, org).orElse(null);
            cursor = parent == null ? null : parent.getParentId();
        }
    }
    private Long organizationId() { return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new); }
    private Long effectiveOrganizationId() { return CurrentUserContext.getEffectiveOrganizationId(); }
    private Long userId() { return CurrentUserContext.getCurrentUserId().orElse(null); }
    private String required(String value) { return value.trim(); }
    private void validatePage(int page, int size) { if (page < 0) throw new IllegalArgumentException("Page must be greater than or equal to zero"); if (size <= 0 || size > MAX_PAGE_SIZE) throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE); }
    private CategoryDto.CategoryResponse response(Category c) { return new CategoryDto.CategoryResponse(c.getId(), c.getOrganizationId(), c.getParentId(), c.getCode(), c.getName(), c.isActive(), c.getVersion(), c.getCreatedAt(), c.getUpdatedAt()); }
    private String json(Category c) { try { Map<String,Object> m = new LinkedHashMap<>(); m.put("id", c.getId()); m.put("organizationId", c.getOrganizationId()); m.put("parentId", c.getParentId()); m.put("code", c.getCode()); m.put("name", c.getName()); m.put("active", c.isActive()); m.put("version", c.getVersion()); return objectMapper.writeValueAsString(m); } catch (JsonProcessingException ex) { throw new IllegalStateException("Unable to serialize category audit snapshot", ex); } }
}
