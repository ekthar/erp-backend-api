package com.none.erp.loyalty.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.loyalty.application.dto.LoyaltyDto;
import com.none.erp.loyalty.domain.exception.LoyaltyExceptions;
import com.none.erp.loyalty.domain.model.LoyaltyAccount;
import com.none.erp.loyalty.domain.model.LoyaltyAccountStatus;
import com.none.erp.loyalty.domain.model.LoyaltyTransaction;
import com.none.erp.loyalty.domain.repository.LoyaltyRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import com.none.erp.shared.domain.type.ActionType;

@Service
public class LoyaltyService {
    private final LoyaltyRepository repository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public LoyaltyService(LoyaltyRepository repository, AuditLogWriter auditLogWriter, ObjectMapper objectMapper) {
        this.repository = repository; this.auditLogWriter = auditLogWriter; this.objectMapper = objectMapper;
    }

    private String auditSnapshot(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize loyalty audit snapshot", e);
        }
    }

    @Transactional
    public LoyaltyDto.AccountResponse createAccount(Long customerId, LoyaltyDto.CreateAccountRequest request) {
        Long organizationId = requiredOrganizationId();
        requireCustomer(organizationId, customerId);
        if (repository.findAccount(organizationId, customerId).isPresent()) throw new LoyaltyExceptions.Conflict("Customer already has a loyalty account");
        String accountNo = request.accountNo() == null || request.accountNo().isBlank()
                ? "LOY-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase(Locale.ROOT)
                : request.accountNo().trim().toUpperCase(Locale.ROOT);
        OffsetDateTime now = OffsetDateTime.now();
        LoyaltyAccount saved = repository.createAccount(new LoyaltyAccount(null, customerId, accountNo, BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP), BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), LoyaltyAccountStatus.ACTIVE.name(), 0L, now, now));
        auditLogWriter.write(organizationId, currentUserId(), "LOYALTY_ACCOUNT", saved.id(), ActionType.CREATE.name(), null, auditSnapshot(saved));
        return accountResponse(saved);
    }

    @Transactional(readOnly = true)
    public LoyaltyDto.AccountResponse getAccount(Long customerId) { return accountResponse(loadAccount(customerId)); }

    @Transactional
    public LoyaltyDto.AccountResponse adjust(Long customerId, LoyaltyDto.AdjustPointsRequest request) {
        Long organizationId = requiredOrganizationId(); LoyaltyAccount existing = loadAccount(customerId);
        String idempotencyKey = request.idempotencyKey() == null || request.idempotencyKey().isBlank()
                ? null : request.idempotencyKey().trim();
        // Idempotent replay: a retried adjustment with the same key returns the account as it
        // stands after the original application, without applying the delta a second time.
        if (idempotencyKey != null
                && repository.findTransactionByIdempotencyKey(organizationId, existing.id(), idempotencyKey).isPresent()) {
            return accountResponse(existing);
        }
        repository.lockAccount(organizationId, existing.id());
        existing = repository.findAccount(organizationId, customerId).orElseThrow(() -> new LoyaltyExceptions.NotFound("Loyalty account", customerId));
        // Re-check under the lock so two concurrent same-key requests serialize instead of
        // both applying; the partial unique index is the final database backstop.
        if (idempotencyKey != null
                && repository.findTransactionByIdempotencyKey(organizationId, existing.id(), idempotencyKey).isPresent()) {
            return accountResponse(existing);
        }
        if (!LoyaltyAccountStatus.ACTIVE.name().equals(existing.status())) throw new LoyaltyExceptions.Conflict("Loyalty account is not active");
        BigDecimal points = exact(request.points(), 4, "Points"); BigDecimal amount = exact(request.amount(), 2, "Monetary amount");
        if (points.signum() == 0 && amount.signum() == 0) throw new LoyaltyExceptions.Conflict("Loyalty adjustment cannot be zero");
        LoyaltyAccount saved = repository.updateBalance(organizationId, existing.id(), points, amount, existing.version()).orElseThrow(() -> new LoyaltyExceptions.Conflict("Insufficient loyalty balance or concurrent update"));
        OffsetDateTime now = OffsetDateTime.now();
        LoyaltyTransaction transaction = repository.createTransaction(new LoyaltyTransaction(null, existing.id(), request.saleId(), request.transactionType().trim().toUpperCase(Locale.ROOT), points, amount, nullable(request.referenceNo()), now, idempotencyKey));
        auditLogWriter.write(organizationId, currentUserId(), "LOYALTY_ACCOUNT", saved.id(), ActionType.ADJUST.name(), auditSnapshot(existing), auditSnapshot(saved));
        return accountResponse(saved);
    }

    @Transactional(readOnly = true)
    public LoyaltyDto.HistoryResponse history(Long customerId, int page, int size) {
        PageRequestValidator.validate(page, size);
        LoyaltyAccount account = loadAccount(customerId);
        List<LoyaltyDto.TransactionResponse> transactions = repository.findTransactions(effectiveOrganizationId(), customerId, size, page * size).stream().map(this::transactionResponse).toList();
        return new LoyaltyDto.HistoryResponse(accountResponse(account), transactions);
    }

    private LoyaltyAccount loadAccount(Long customerId) { Long organizationId = effectiveOrganizationId(); requireCustomer(organizationId, customerId); return repository.findAccount(organizationId, customerId).orElseThrow(() -> new LoyaltyExceptions.NotFound("Loyalty account", customerId)); }
    private void requireCustomer(Long organizationId, Long customerId) { if (!repository.customerExists(organizationId, customerId)) throw new LoyaltyExceptions.NotFound("Customer", customerId); }
    private Long requiredOrganizationId() { return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new); }
    private Long effectiveOrganizationId() { return CurrentUserContext.getEffectiveOrganizationId(); }
    private Long currentUserId() { return CurrentUserContext.getCurrentUserId().orElse(null); }
    private String nullable(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private BigDecimal exact(BigDecimal value, int scale, String label) { try { return value.setScale(scale, RoundingMode.UNNECESSARY); } catch (ArithmeticException e) { throw new LoyaltyExceptions.Conflict(label + " has too many decimal places"); } }
    private LoyaltyDto.AccountResponse accountResponse(LoyaltyAccount a) { return new LoyaltyDto.AccountResponse(a.id(), a.customerId(), a.accountNo(), a.pointsBalance(), a.monetaryBalance(), a.status(), a.version(), a.createdAt(), a.updatedAt()); }
    private LoyaltyDto.TransactionResponse transactionResponse(LoyaltyTransaction t) { return new LoyaltyDto.TransactionResponse(t.id(), t.accountId(), t.saleId(), t.transactionType(), t.points(), t.amount(), t.referenceNo(), t.createdAt()); }
}
