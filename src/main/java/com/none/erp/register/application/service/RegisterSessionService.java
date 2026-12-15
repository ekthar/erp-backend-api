package com.none.erp.register.application.service;

import com.none.erp.shared.domain.security.DataScopeType;
import com.none.erp.accounting.application.contract.LedgerPostingContract;
import com.none.erp.register.application.dto.RegisterDto.RegisterResponse;
import com.none.erp.register.application.dto.RegisterSessionDto.*;
import com.none.erp.register.domain.model.Register;
import com.none.erp.register.domain.model.RegisterSession;
import com.none.erp.register.domain.model.RegisterSessionDayTotals;
import com.none.erp.register.domain.model.RegisterSessionStatus;
import com.none.erp.register.domain.repository.RegisterSessionRepository;
import com.none.erp.register.infrastructure.persistence.jooq.JooqRegisterRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.shared.infrastructure.constant.SecurityConstants;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.security.SecurityUtils;
import com.none.erp.store.domain.repository.StoreRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

@Service
public class RegisterSessionService {

    private static final String ROLE_STORE_MANAGER = "STOREMANAGER";

    /** sourceType stamped on ledger postings for register cash variance. */
    static final String VARIANCE_SOURCE_TYPE = "REGISTER_VARIANCE";

    private final RegisterSessionRepository sessionRepository;
    private final JooqRegisterRepository registerRepository;
    private final StoreRepository storeRepository;
    private final SecurityUtils securityUtils;
    private final LedgerPostingContract ledgerPostingContract;

    public RegisterSessionService(
            RegisterSessionRepository sessionRepository,
            JooqRegisterRepository registerRepository,
            StoreRepository storeRepository,
            SecurityUtils securityUtils,
            LedgerPostingContract ledgerPostingContract) {
        this.sessionRepository = sessionRepository;
        this.registerRepository = registerRepository;
        this.storeRepository = storeRepository;
        this.securityUtils = securityUtils;
        this.ledgerPostingContract = ledgerPostingContract;
    }

    @Transactional
    public RegisterSessionResponse openSession(OpenSessionRequest request, Long targetStoreId) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();

        Long userId = CurrentUserContext.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("Unauthenticated user context"));

        // 1. Resolve store context securely (respects X-Store-ID or active store, allows admin override if permitted)
        Long storeId = CurrentUserContext.resolveWriteStoreId(targetStoreId);

        OffsetDateTime now = OffsetDateTime.now();

        // 2. Validate store belongs to the caller's organization, then that the register
        // exists within the effective store.
        storeRepository.findByIdAndOrganizationId(storeId, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid store or access denied."));

        Register register = this.registerRepository.findByIdAndStoreId(request.registerId(), storeId)
                .orElseThrow(() -> new IllegalArgumentException(
                        String.format("Register not found with ID %d for store ID %d", request.registerId(), storeId)
                ));

        // 3. Check for active session duplication
        if(this.sessionRepository.sessionExists(request.registerId(), storeId) > 0){
            throw new IllegalArgumentException(
                    String.format("An active session already exists for register ID %d in store ID %d.", request.registerId(), storeId)
            );
        }

        if(this.sessionRepository.findByOpenedUser(userId, storeId, organizationId) > 0){
            throw new IllegalArgumentException(
                    String.format("An active session already exists for user ID %d in register %d at store ID %d.", userId, request.registerId(), storeId)
            );
        }

        RegisterSession session = new RegisterSession(
                null,
                request.registerId(),
                register,
                userId,
                null,
                null,
                null,
                now,
                null,
                request.openingCash(),
                null,
                null,
                null,
                RegisterSessionStatus.OPEN.code(),
                request.businessDate(),
                now,
                now
        );

        RegisterSession saved = sessionRepository.save(session);
        return mapToResponse(saved);
    }

    @Transactional
    public RegisterSessionResponse closeSession(Long sessionId, CloseSessionRequest request, Long targetStoreId) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        Long currentUserId = CurrentUserContext.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("Unauthenticated user context"));

        // 1. Resolve store context safely (respects active store context or permits admin override)
        Long effectiveStoreId = CurrentUserContext.resolveWriteStoreId(targetStoreId);

        // 2. Validate store belongs to the caller's organization, then fetch the session
        // within the effective store.
        storeRepository.findByIdAndOrganizationId(effectiveStoreId, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid store or access denied."));

        RegisterSession existing = sessionRepository.findByIdAndStoreId(sessionId, effectiveStoreId)
                .orElseThrow(() -> new IllegalArgumentException(
                        String.format("Register session %d not found for store %d", sessionId, effectiveStoreId)
                ));

        // 3. State Check: Prevent duplicate closes. Mirror the original semantics exactly:
        // throw only when the session is already CLOSED and otherwise proceed, keeping the
        // same domain IllegalStateException (and message) rather than rejecting every
        // non-OPEN state or surfacing fromCode's IllegalArgumentException.
        if (RegisterSessionStatus.fromCode(existing.getStatus()).isClosed()) {
            throw new IllegalStateException("Session is already closed.");
        }

        // 4. Ownership / Privilege Check:
        // Cashiers can only close their own open sessions unless they are SuperAdmin or Org/Store Managers
        boolean isOwner = currentUserId.equals(existing.getOpenedBy());
        boolean isPrivileged = sessionRepository.hasAnyRole(currentUserId, organizationId, List.of(
                SecurityConstants.ROLE_SUPER_ADMIN,
                SecurityConstants.ROLE_ORG_ADMIN,
                ROLE_STORE_MANAGER));

        if (!isOwner && !isPrivileged) {
            throw new SecurityException("You do not have permission to close a POS session opened by another user.");
        }

        // 5. Calculate Financial Balance server-side: opening float plus the net cash
        // movement recorded for this session (cash payments in minus cash refunds out).
        // The client's expectedCash is informational only and can no longer mask variance.
        BigDecimal expected = existing.getOpeningCash()
                .add(sessionRepository.sumNetCashMovement(sessionId));
        BigDecimal variance = request.closingCash().subtract(expected);
        OffsetDateTime now = OffsetDateTime.now();

        // 6. Build closed session record
        RegisterSession closedSession = new RegisterSession(
                existing.getId(),
                existing.getRegisterId(),
                existing.getRegister(),
                existing.getOpenedBy(),
                existing.getOpenedByUser(),
                currentUserId,
                null,
                existing.getOpenedAt(),
                now,
                existing.getOpeningCash(),
                expected,
                request.closingCash(),
                variance,
                RegisterSessionStatus.CLOSED.code(),
                existing.getBusinessDate(),
                existing.getCreatedAt(),
                now
        );

        RegisterSession saved = sessionRepository.save(closedSession);
        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public RegisterSessionResponse getSessionById(Long sessionId, Long storeId) {
        return sessionRepository.findByIdAndStoreId(sessionId, storeId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new IllegalArgumentException("Register session not found: " + sessionId));
    }

    @Transactional(readOnly = true)
    public PageResponse<RegisterSessionResponse> getAllSessions(int page, int size, Long storeId, String search) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        storeRepository.findByIdAndOrganizationId(storeId, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid store or access denied."));

        DataScopeType evaluatedScope = this.securityUtils.resolveDataScopeForPermission("register-sessions:read");

        int offset = page * size;
        ResponseDto.PageResult<RegisterSession> pageResult = sessionRepository.findAllByStoreId(organizationId, storeId, search, size, offset, evaluatedScope);

        List<RegisterSessionResponse> list = pageResult.content().stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(list, page, size, pageResult.totalElements());
    }

    /**
     * Back-office day-close verification: PENDING_VERIFICATION -> VERIFIED.
     * The session must be a closed POS session; anything not pending verification
     * (already verified, already day-closed) is a conflict (IllegalStateException -> 409).
     */
    @Transactional
    public RegisterSessionResponse verifyDayClose(Long sessionId, Long targetStoreId) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        Long currentUserId = CurrentUserContext.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("Unauthenticated user context"));

        Long effectiveStoreId = CurrentUserContext.resolveWriteStoreId(targetStoreId);
        storeRepository.findByIdAndOrganizationId(effectiveStoreId, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid store or access denied."));

        RegisterSession session = sessionRepository.findByIdAndStoreId(sessionId, effectiveStoreId)
                .orElseThrow(() -> new IllegalArgumentException(
                        String.format("Register session %d not found for store %d", sessionId, effectiveStoreId)));

        if (!RegisterSessionStatus.fromCode(session.getStatus()).isClosed()) {
            throw new IllegalStateException("Only closed sessions can be verified.");
        }

        // Compare-and-swap on day_close_status: doubles as the optimistic guard against
        // concurrent verification or a session already verified/day-closed.
        int updated = sessionRepository.markDayCloseVerified(sessionId, currentUserId, OffsetDateTime.now());
        if (updated == 0) {
            throw new IllegalStateException(
                    String.format("Register session %d is not pending day-close verification.", sessionId));
        }

        return sessionRepository.findByIdAndStoreId(sessionId, effectiveStoreId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new IllegalStateException("Failed to retrieve verified register session."));
    }

    /**
     * Posts the closed session's cash variance to the ledger through the accounting
     * {@link LedgerPostingContract} (never accounting tables directly) and terminates
     * the day-close workflow: VERIFIED -> CLOSED.
     *
     * <p>A shortage (negative variance) debits the variance account and credits the cash
     * account; an excess (positive variance) is reversed. Idempotency is delegated to the
     * posting engine on (organizationId, sourceType="REGISTER_VARIANCE", sourceId=session id).
     * The compare-and-swap VERIFIED -> CLOSED is the optimistic guard against concurrent
     * posting; a failure rolls the ledger posting back in the same transaction.</p>
     */
    @Transactional
    public RegisterSessionResponse postVariance(Long sessionId, PostVarianceRequest request, Long targetStoreId) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();

        Long effectiveStoreId = CurrentUserContext.resolveWriteStoreId(targetStoreId);
        storeRepository.findByIdAndOrganizationId(effectiveStoreId, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid store or access denied."));

        RegisterSession session = sessionRepository.findByIdAndStoreId(sessionId, effectiveStoreId)
                .orElseThrow(() -> new IllegalArgumentException(
                        String.format("Register session %d not found for store %d", sessionId, effectiveStoreId)));

        if (!RegisterSessionStatus.fromCode(session.getStatus()).isClosed()) {
            throw new IllegalStateException("Variance can only be posted for a closed session.");
        }
        BigDecimal variance = session.getVariance();
        if (variance == null || variance.signum() == 0) {
            throw new IllegalArgumentException("Session variance is zero; there is nothing to post.");
        }
        if (request.postToEmployee() && request.employeeId() == null) {
            throw new IllegalArgumentException("postToEmployee requires an employeeId.");
        }

        BigDecimal magnitude = variance.abs();
        // Shortage (variance < 0): debit the variance account, credit the cash account.
        // Excess (variance > 0): reversed.
        LedgerPostingContract.LedgerLine debitLine = variance.signum() < 0
                ? new LedgerPostingContract.LedgerLine(request.varianceAccountId(), magnitude, null, null, null, null, null)
                : new LedgerPostingContract.LedgerLine(request.cashAccountId(), magnitude, null, null, null, null, null);
        LedgerPostingContract.LedgerLine creditLine = variance.signum() < 0
                ? new LedgerPostingContract.LedgerLine(request.cashAccountId(), null, magnitude, null, null, null, null)
                : new LedgerPostingContract.LedgerLine(request.varianceAccountId(), null, magnitude, null, null, null, null);

        LedgerPostingContract.LedgerPostingCommand command = new LedgerPostingContract.LedgerPostingCommand(
                organizationId,
                effectiveStoreId,
                session.getBusinessDate(),
                VARIANCE_SOURCE_TYPE,
                sessionId,
                String.format("Register session %d cash variance %s", sessionId, variance.toPlainString()),
                List.of(debitLine, creditLine));

        Long journalId = ledgerPostingContract.postBalancedEntry(command);

        Long postedToEmployeeId = request.postToEmployee() ? request.employeeId() : null;
        int updated = sessionRepository.postDayCloseVariance(sessionId, journalId, postedToEmployeeId);
        if (updated == 0) {
            throw new IllegalStateException(
                    String.format("Register session %d is not verified for day close.", sessionId));
        }

        return sessionRepository.findByIdAndStoreId(sessionId, effectiveStoreId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new IllegalStateException("Failed to retrieve day-closed register session."));
    }

    /**
     * Single-session day (counter shift) breakdown. Mirrors the {@code counter_shift}
     * report data source; the derivation duplication between the read model and
     * {@link RegisterSessionDayTotals} is intentional and documented.
     */
    @Transactional(readOnly = true)
    public DayReportResponse getDayReport(Long sessionId, Long storeId) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        storeRepository.findByIdAndOrganizationId(storeId, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid store or access denied."));

        RegisterSession session = sessionRepository.findByIdAndStoreId(sessionId, storeId)
                .orElseThrow(() -> new IllegalArgumentException("Register session not found: " + sessionId));

        RegisterSessionDayTotals totals = sessionRepository.findDayTotals(sessionId, storeId)
                .orElseThrow(() -> new IllegalArgumentException("Register session not found: " + sessionId));

        return new DayReportResponse(
                session.getId(),
                session.getRegisterId(),
                session.getBusinessDate(),
                totals.shiftName(),
                session.getStatus(),
                totals.dayCloseStatus(),
                session.getOpeningCash(),
                session.getOpeningCash(),
                totals.cashSaleAmount(),
                totals.cardSaleAmount(),
                totals.upiAmount(),
                totals.cardAmount(),
                totals.couponAmount(),
                totals.redeemAmount(),
                totals.creditAmount(),
                totals.salesReturnAmount(),
                totals.srAdjustedAmount(),
                totals.refundAmount(),
                totals.prepaidCouponAmount(),
                totals.adjustAmount(),
                totals.cashBalance(),
                session.getClosingCash(),
                session.getExpectedCash(),
                totals.grandTotal(),
                session.getOpenedByUser() != null
                        ? new UserSummaryResponse(session.getOpenedByUser().id(), session.getOpenedByUser().name(), session.getOpenedByUser().email())
                        : null
        );
    }

    private RegisterSessionResponse mapToResponse(RegisterSession session) {
        RegisterResponse registerResponse = session.getRegister() != null ? new RegisterResponse(
                session.getRegister().getId(),
                session.getRegister().getStoreId(),
                session.getRegister().getCode(),
                session.getRegister().getName(),
                session.getRegister().getWarehouseId(),
                session.getRegister().getCashAccountId(),
                session.getRegister().getDefaultPriceListId(),
                session.getRegister().getDeviceId(),
                session.getRegister().isActive(),
                session.getRegister().getCreatedAt(),
                session.getRegister().getUpdatedAt()
        ) : null;

        UserSummaryResponse openedBy = session.getOpenedByUser() != null ?
                new UserSummaryResponse(session.getOpenedByUser().id(), session.getOpenedByUser().name(), session.getOpenedByUser().email()) : null;

        UserSummaryResponse closedBy = session.getClosedByUser() != null ?
                new UserSummaryResponse(session.getClosedByUser().id(), session.getClosedByUser().name(), session.getClosedByUser().email()) : null;

        return new RegisterSessionResponse(
                session.getId(),
                session.getRegisterId(),
                registerResponse,
                openedBy,
                closedBy,
                session.getOpenedAt(),
                session.getClosedAt(),
                session.getOpeningCash(),
                session.getExpectedCash(),
                session.getClosingCash(),
                session.getVariance(),
                session.getStatus(),
                session.getBusinessDate(),
                session.getCreatedAt(),
                session.getUpdatedAt()
        );
    }
}
