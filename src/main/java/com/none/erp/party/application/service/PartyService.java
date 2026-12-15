package com.none.erp.party.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.party.application.dto.PartyDto;
import com.none.erp.party.domain.exception.PartyExceptions;
import com.none.erp.party.domain.model.Party;
import com.none.erp.party.domain.repository.PartyRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.domain.type.ActionType;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class PartyService {

    /**
     * Party types owned by dedicated modules. Their base rows must stay consistent with the
     * subtype tables, so the generic Party API refuses to write them (HTTP 400/409) and directs
     * callers to /api/v1/customers or /api/v1/suppliers instead. {@code BOTH} is NOT managed by
     * a dedicated module: it is the dual customer+supplier role and is a first-class type the
     * generic Party API creates and maintains directly.
     */
    private static final Set<String> MANAGED_TYPES = Set.of("CUSTOMER", "SUPPLIER");

    /** Dual-role party type: acts as both customer and supplier. */
    public static final String DUAL_ROLE_TYPE = "BOTH";

    private final PartyRepository repository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public PartyService(PartyRepository repository,
                        AuditLogWriter auditLogWriter,
                        ObjectMapper objectMapper) {
        this.repository = repository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public PartyDto.PartyResponse create(PartyDto.CreatePartyRequest request) {
        Long organizationId = requiredOrganizationId();
        String partyType = request.partyType().trim().toUpperCase(Locale.ROOT);
        if (MANAGED_TYPES.contains(partyType)) {
            throw new PartyExceptions.Conflict(
                    partyType + " parties are managed by their dedicated module");
        }
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (repository.codeExists(organizationId, code, null)) {
            throw new PartyExceptions.AlreadyExists("Party code already exists: " + code);
        }
        OffsetDateTime now = OffsetDateTime.now();
        Party party = new Party(
                null,
                organizationId,
                partyType,
                code,
                request.legalName().trim(),
                request.displayName().trim(),
                nullable(request.taxNumber()),
                nullable(request.phone()),
                nullable(request.email()),
                true,
                now,
                now,
                currentUserId(),
                currentUserId());
        Party saved = repository.create(party);
        auditLogWriter.write(organizationId, currentUserId(), "PARTY", saved.getId(),
                ActionType.CREATE.name(), null, audit(saved));
        return response(saved);
    }

    @Transactional(readOnly = true)
    public PartyDto.PartyResponse get(Long id) {
        return response(repository.findById(effectiveOrganizationId(), id)
                .orElseThrow(() -> new PartyExceptions.NotFound(id)));
    }

    @Transactional(readOnly = true)
    public PageResponse<PartyDto.PartyResponse> list(
            String partyType, String search, Boolean active, int page, int size) {
        PageRequestValidator.validate(page, size);
        Long organizationId = effectiveOrganizationId();
        List<PartyDto.PartyResponse> content = repository
                .findAll(organizationId, partyType, search, active, size, page * size).stream()
                .map(this::response)
                .toList();
        return PageResponse.of(content, page, size,
                repository.count(organizationId, partyType, search, active));
    }

    @Transactional
    public PartyDto.PartyResponse update(Long id, PartyDto.UpdatePartyRequest request) {
        Long organizationId = requiredOrganizationId();
        Party existing = load(id, organizationId);
        rejectManagedType(existing);
        Party changed = new Party(
                id,
                organizationId,
                existing.getPartyType(),
                existing.getCode(),
                request.legalName().trim(),
                request.displayName().trim(),
                nullable(request.taxNumber()),
                nullable(request.phone()),
                nullable(request.email()),
                request.active(),
                existing.getCreatedAt(),
                OffsetDateTime.now(),
                existing.getCreatedBy(),
                currentUserId());
        Party saved = repository.update(changed)
                .orElseThrow(() -> new PartyExceptions.NotFound(id));
        auditLogWriter.write(organizationId, currentUserId(), "PARTY", id,
                ActionType.UPDATE.name(), audit(existing), audit(saved));
        return response(saved);
    }

    @Transactional
    public PartyDto.PartyResponse changeStatus(Long id, boolean active) {
        Long organizationId = requiredOrganizationId();
        Party existing = load(id, organizationId);
        rejectManagedType(existing);
        Party saved = repository.updateStatus(organizationId, id, active)
                .orElseThrow(() -> new PartyExceptions.NotFound(id));
        auditLogWriter.write(organizationId, currentUserId(), "PARTY", id,
                active ? ActionType.ACTIVATE.name() : ActionType.DEACTIVATE.name(),
                audit(existing), audit(saved));
        return response(saved);
    }

    private void rejectManagedType(Party party) {
        if (MANAGED_TYPES.contains(party.getPartyType())) {
            throw new PartyExceptions.Conflict(
                    party.getPartyType() + " parties are managed by their dedicated module");
        }
    }

    private Party load(Long id, Long organizationId) {
        return repository.findById(organizationId, id)
                .orElseThrow(() -> new PartyExceptions.NotFound(id));
    }

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private String audit(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize party audit snapshot", e);
        }
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private String nullable(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private PartyDto.PartyResponse response(Party party) {
        return new PartyDto.PartyResponse(
                party.getId(),
                party.getOrganizationId(),
                party.getPartyType(),
                party.getCode(),
                party.getLegalName(),
                party.getDisplayName(),
                party.getTaxNumber(),
                party.getPhone(),
                party.getEmail(),
                party.isActive(),
                party.getCreatedAt(),
                party.getUpdatedAt());
    }
}
