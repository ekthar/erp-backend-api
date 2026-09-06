package com.none.erp.register.domain.model;

import java.math.BigDecimal;

/**
 * Per-session counter/day totals computed from the real source tables
 * (payments + payment_methods, sale_coupon_redemptions, loyalty_transactions,
 * sales, sale_returns + sale_return_lines, refunds). The session header fields
 * (opening cash, closing cash, employee) live on {@link RegisterSession}; this
 * record carries only the derived amounts, so the day-close report composes both.
 *
 * <p>Mirrors the {@code reporting_counter_shift} read model consumed by the report
 * engine; the duplication is intentional (documented in the day-report endpoint).</p>
 *
 * @param shiftName           the session's shift label (register_sessions.shift_name; nullable)
 * @param dayCloseStatus      the back-office day-close lifecycle status of the session
 * @param cashSaleAmount      completed CASH payments on the session's non-voided sales
 * @param cardSaleAmount      completed CARD/CREDIT_CARD/DEBIT_CARD payments
 * @param upiAmount           completed UPI payments
 * @param cardAmount          card payments net of card refunds (settlement view)
 * @param couponAmount        REDEEMED sale_coupon_redemptions discounts
 * @param redeemAmount        loyalty_transactions (type REDEEM) amounts
 * @param creditAmount        non-voided CREDIT-type sales grand totals
 * @param salesReturnAmount   completed sale return line refund amounts
 * @param srAdjustedAmount    0 — no sale-return-to-inventory adjustment concept exists yet
 * @param refundAmount        approved/processing/processed refunds, all methods
 * @param prepaidCouponAmount 0 — no prepaid-coupon-sale concept exists yet
 * @param adjustAmount        0 — no manual cash drawer adjustment concept exists yet
 * @param cashBalance         opening cash + cash sales − cash refunds (no payout concept yet)
 * @param grandTotal          cash + card + UPI + credit + coupon + redeem − returns − refunds
 */
public record RegisterSessionDayTotals(
        String shiftName,
        String dayCloseStatus,
        BigDecimal cashSaleAmount,
        BigDecimal cardSaleAmount,
        BigDecimal upiAmount,
        BigDecimal cardAmount,
        BigDecimal couponAmount,
        BigDecimal redeemAmount,
        BigDecimal creditAmount,
        BigDecimal salesReturnAmount,
        BigDecimal srAdjustedAmount,
        BigDecimal refundAmount,
        BigDecimal prepaidCouponAmount,
        BigDecimal adjustAmount,
        BigDecimal cashBalance,
        BigDecimal grandTotal
) {}
