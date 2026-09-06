package com.none.erp.report.service.provider;

import com.none.erp.report.domain.Aggregation;
import com.none.erp.report.domain.catalog.FieldCatalog;
import com.none.erp.report.domain.catalog.MeasureField;
import com.none.erp.report.service.ReportDataSourceProvider;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

/**
 * Counter Shift (POS day) report over the {@code reporting_counter_shift} read
 * model — one row per register session, derived from the real source tables
 * (payments / payment_methods for tender breakdown, sale_coupon_redemptions for
 * coupon amounts, loyalty_transactions for redemptions, sales for credit sales,
 * sale_returns + sale_return_lines for returns and refunds for refunds).
 *
 * <p>Field mapping (report field -> source):</p>
 * <ul>
 *   <li>{@code opening_physical_cash} / {@code opening_system_cash} ->
 *       {@code register_sessions.opening_cash} — the opening count is the only
 *       opening figure captured, so physical and system opening cash are
 *       indistinguishable today (documented assumption).</li>
 *   <li>{@code cash_sale_amount} / {@code card_sale_amount} / {@code upi_amount} ->
 *       completed {@code payments} on the session's non-voided sales, classified by
 *       {@code payment_methods.method_type} (CASH / CARD+CREDIT_CARD+DEBIT_CARD / UPI).</li>
 *   <li>{@code card_amount} -> card payments net of card refunds (the card settlement
 *       figure); {@code cash_balance} -> opening cash + cash sales − cash refunds
 *       (no payout concept exists yet).</li>
 *   <li>{@code coupon_amount} -> {@code sale_coupon_redemptions.discount_amount}
 *       (status REDEEMED); {@code redeem_amount} -> {@code loyalty_transactions.amount}
 *       (transaction_type REDEEM); {@code credit_amount} -> {@code sales.grand_total}
 *       where {@code sale_type = 'CREDIT'} (documented convention).</li>
 *   <li>{@code sales_return_amount} -> completed {@code sale_return_lines.refund_amount};
 *       {@code refund_amount} -> approved {@code refunds}.</li>
 *   <li>{@code sr_adjusted_amount}, {@code prepaid_coupon_amount},
 *       {@code adjust_amount} -> constant 0: no sale-return adjustment, prepaid
 *       coupon sale or manual cash-adjustment concept exists in the data model yet.</li>
 *   <li>{@code closing_physical_cash} -> {@code register_sessions.closing_cash};
 *       {@code closing_system_cash} -> {@code register_sessions.expected_cash}.</li>
 *   <li>{@code grand_total} -> cash + card + UPI + credit + coupon + redeem
 *       − returns − refunds.</li>
 * </ul>
 *
 * <p>Filters: {@code register_id} (Counter), {@code business_date} (Date) and
 * {@code shift_name} (Shift Name) — omitting the shift filter (or the client
 * treating 'all'/blank as "no filter") reports every shift for the day.</p>
 */
@Component
public class CounterShiftReportProvider implements ReportDataSourceProvider {

    static final String TABLE = "reporting_counter_shift";

    private static final Set<Aggregation> MONEY = Set.of(
            Aggregation.SUM, Aggregation.AVG, Aggregation.MIN, Aggregation.MAX);

    private final FieldCatalog catalog = FieldCatalog.builder(TABLE, "organization_id")
            .timeBucketField("business_date")
            .dimension("business_date", "business_date", LocalDate.class)
            .dimension("store_id", "store_id", Long.class)
            .dimension("register_id", "register_id", Long.class)
            .dimension("session_id", "session_id", Long.class)
            .dimension("shift_name", "shift_name", String.class)
            .dimension("session_status", "session_status", String.class)
            .dimension("day_close_status", "day_close_status", String.class)
            .dimension("opened_by", "opened_by", Long.class)
            .dimension("opened_by_name", "opened_by_name", String.class)
            .measure(new MeasureField("opening_physical_cash", "opening_physical_cash", BigDecimal.class, MONEY))
            .measure(new MeasureField("opening_system_cash", "opening_system_cash", BigDecimal.class, MONEY))
            .measure(new MeasureField("cash_sale_amount", "cash_sale_amount", BigDecimal.class, MONEY))
            .measure(new MeasureField("card_sale_amount", "card_sale_amount", BigDecimal.class, MONEY))
            .measure(new MeasureField("upi_amount", "upi_amount", BigDecimal.class, MONEY))
            .measure(new MeasureField("card_amount", "card_amount", BigDecimal.class, MONEY))
            .measure(new MeasureField("coupon_amount", "coupon_amount", BigDecimal.class, MONEY))
            .measure(new MeasureField("redeem_amount", "redeem_amount", BigDecimal.class, MONEY))
            .measure(new MeasureField("credit_amount", "credit_amount", BigDecimal.class, MONEY))
            .measure(new MeasureField("sales_return_amount", "sales_return_amount", BigDecimal.class, MONEY))
            .measure(new MeasureField("sr_adjusted_amount", "sr_adjusted_amount", BigDecimal.class, MONEY))
            .measure(new MeasureField("refund_amount", "refund_amount", BigDecimal.class, MONEY))
            .measure(new MeasureField("prepaid_coupon_amount", "prepaid_coupon_amount", BigDecimal.class, MONEY))
            .measure(new MeasureField("adjust_amount", "adjust_amount", BigDecimal.class, MONEY))
            .measure(new MeasureField("cash_balance", "cash_balance", BigDecimal.class, MONEY))
            .measure(new MeasureField("closing_physical_cash", "closing_physical_cash", BigDecimal.class, MONEY))
            .measure(new MeasureField("closing_system_cash", "closing_system_cash", BigDecimal.class, MONEY))
            .measure(new MeasureField("grand_total", "grand_total", BigDecimal.class, MONEY))
            .build();

    @Override
    public String logicalName() {
        return "counter_shift";
    }

    @Override
    public FieldCatalog catalog() {
        return catalog;
    }
}
