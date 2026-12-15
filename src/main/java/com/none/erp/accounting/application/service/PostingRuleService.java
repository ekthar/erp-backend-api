package com.none.erp.accounting.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.accounting.application.dto.AccountingDto;
import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.PostingRule;
import com.none.erp.accounting.domain.repository.AccountingRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import com.none.erp.shared.domain.type.ActionType;

/**
 * CRUD for accounting-owned posting rules. Guarded by {@code accounting:manage}.
 * Rules are organization-scoped, audited, and optimistic-locked, mirroring the
 * chart-of-accounts write conventions.
 */
@Service
public class PostingRuleService {

    private static final String ENTITY = "POSTING_RULE";

    private final AccountingRepository repository;
    private final AuditLogWriter audit;
    private final ObjectMapper objectMapper;

    public PostingRuleService(AccountingRepository repository, AuditLogWriter audit, ObjectMapper objectMapper) {
        this.repository = repository;
        this.audit = audit;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public AccountingDto.PostingRuleResponse create(AccountingDto.CreatePostingRuleRequest request) {
        Long org = organizationId();
        String sourceType = normalize(request.sourceType());
        String ruleKey = normalize(request.ruleKey());
        if (!repository.accountIsActive(request.accountId(), org)) {
            throw new AccountingExceptions.InactiveAccount(request.accountId());
        }
        if (repository.existsPostingRule(org, sourceType, ruleKey)) {
            throw new AccountingExceptions.AlreadyExists(sourceType + "/" + ruleKey);
        }
        OffsetDateTime now = OffsetDateTime.now();
        PostingRule saved = repository.createPostingRule(new PostingRule(null, org, sourceType, ruleKey,
                request.accountId(), true, 0L, now, now, userId(), userId()));
        audit.write(org, userId(), ENTITY, saved.getId(), ActionType.CREATE.name(), null, json(saved));
        return response(saved);
    }

    @Transactional
    public AccountingDto.PostingRuleResponse update(Long id, AccountingDto.UpdatePostingRuleRequest request) {
        Long org = organizationId();
        PostingRule existing = repository.findPostingRule(id, org)
                .orElseThrow(() -> new AccountingExceptions.NotFound("Posting rule", id));
        if (!repository.accountIsActive(request.accountId(), org)) {
            throw new AccountingExceptions.InactiveAccount(request.accountId());
        }
        existing.setAccountId(request.accountId());
        existing.setActive(request.active());
        existing.setUpdatedAt(OffsetDateTime.now());
        existing.setUpdatedBy(userId());
        PostingRule saved = repository.updatePostingRule(existing, request.expectedVersion())
                .orElseThrow(() -> new AccountingExceptions.VersionConflict("Posting rule", id));
        audit.write(org, userId(), ENTITY, id, ActionType.UPDATE.name(), json(existing), json(saved));
        return response(saved);
    }

    @Transactional(readOnly = true)
    public AccountingDto.PostingRuleResponse get(Long id) {
        return response(repository.findPostingRule(id, effectiveOrganizationId())
                .orElseThrow(() -> new AccountingExceptions.NotFound("Posting rule", id)));
    }

    @Transactional(readOnly = true)
    public List<AccountingDto.PostingRuleResponse> list(String sourceType) {
        String normalized = (sourceType == null || sourceType.isBlank())
                ? null : normalize(sourceType);
        return repository.listPostingRules(effectiveOrganizationId(), normalized).stream().map(this::response).toList();
    }

    private String normalize(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private Long organizationId() {
        return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new);
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private Long userId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private AccountingDto.PostingRuleResponse response(PostingRule r) {
        return new AccountingDto.PostingRuleResponse(r.getId(), r.getOrganizationId(), r.getSourceType(),
                r.getRuleKey(), r.getAccountId(), r.isActive(), r.getVersion(), r.getCreatedAt(), r.getUpdatedAt());
    }

    private String json(PostingRule r) {
        try {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("organizationId", r.getOrganizationId());
            m.put("sourceType", r.getSourceType());
            m.put("ruleKey", r.getRuleKey());
            m.put("accountId", r.getAccountId());
            m.put("active", r.isActive());
            m.put("version", r.getVersion());
            return objectMapper.writeValueAsString(m);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize posting rule audit snapshot", ex);
        }
    }
}
