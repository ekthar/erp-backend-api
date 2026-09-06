package com.none.erp.register.domain.repository;

import com.none.erp.register.domain.model.RegisterSession;
import com.none.erp.register.domain.model.RegisterSessionDayTotals;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.shared.domain.security.DataScopeType;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface RegisterSessionRepository {
    Optional<RegisterSession> findByIdAndStoreId(Long id, Long storeId);
    ResponseDto.PageResult<RegisterSession> findAllByStoreId(Long organizationId, Long storeId, String search, int limit, int offset, DataScopeType evaluatedScope);
    long countByStoreId(Long storeId);
    RegisterSession save(RegisterSession session);
    Long sessionExists(@NotNull Long registerId, Long storeId);
    Long findByOpenedUser(@NotNull Long openedById, Long storeId, Long organizationId);

    /**
     * Sums the net cash movement recorded for a register session: completed CASH payments
     * on the session's non-voided sales minus completed CASH refunds against those sales.
     * Used to compute the expected drawer cash server-side when closing a session.
     *
     * @return net cash movement (cash in minus cash out); never null
     */
    BigDecimal sumNetCashMovement(Long sessionId);

    /**
     * Whether the given user holds any of the supplied role codes (scoped to the
     * organization when one is provided). Backs privileged operations such as a
     * manager closing a session opened by another user.
     */
    boolean hasAnyRole(Long userId, Long organizationId, List<String> roleCodes);

    /**
     * Optimistic day-close transition PENDING_VERIFICATION -> VERIFIED. The update
     * is a compare-and-swap on {@code day_close_status}, so a concurrent verify or
     * an already-verified/closed session updates nothing.
     *
     * @return the number of rows updated (1 on success, 0 when not pending verification)
     */
    int markDayCloseVerified(Long sessionId, Long verifiedBy, OffsetDateTime verifiedAt);

    /**
     * Terminal day-close transition VERIFIED -> CLOSED, recording the ledger journal
     * entry that posted the cash variance and the optional employee the variance was
     * charged to. Compare-and-swap on {@code day_close_status} guards double posting.
     *
     * @return the number of rows updated (1 on success, 0 when not verified)
     */
    int postDayCloseVariance(Long sessionId, Long journalId, Long postedToEmployeeId);

    /**
     * Computes the counter/day totals for one session from the real source tables
     * (payments, sale_coupon_redemptions, loyalty_transactions, sales, sale_returns,
     * refunds) — the same derivation as the {@code reporting_counter_shift} read
     * model, scoped to the given store through the registers join.
     */
    Optional<RegisterSessionDayTotals> findDayTotals(Long sessionId, Long storeId);
}