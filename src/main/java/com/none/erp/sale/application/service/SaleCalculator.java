package com.none.erp.sale.application.service;

import com.none.erp.sale.domain.exception.SaleExceptions;
import com.none.erp.sale.domain.model.SaleTax;
import com.none.erp.tax.application.service.GstCalculator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Standalone, stateless component that computes authoritative sale line amounts,
 * aggregate totals, and per-component tax snapshots on the server.
 *
 * <p>It is the single source of truth for sale money math: the tax is always
 * derived from the resolved GST context via {@link GstCalculator} rather than
 * trusting client-supplied taxable/tax amounts. Each helper method owns exactly
 * one responsibility (gross, taxable, tax, net, margin, aggregation), so the
 * class can be reused freely across the platform.
 */
@org.springframework.stereotype.Component
public class SaleCalculator {

    private static final String CGST = "CGST";
    private static final String SGST = "SGST";
    private static final String IGST = "IGST";
    private static final String CESS = "CESS";

    private final GstCalculator gstCalculator;

    public SaleCalculator(GstCalculator gstCalculator) {
        this.gstCalculator = gstCalculator;
    }

    /**
     * Computes authoritative per-line amounts, totals, and tax snapshots for a sale.
     */
    public Result calculate(Input input) {
        boolean intraState = isIntraState(input.registrationState(), input.placeOfSupplyState());
        List<LineResult> lines = new ArrayList<>();
        for (LineInput line : input.lines()) {
            lines.add(calculateLine(line, intraState, input.taxInclusive()));
        }
        Totals totals = aggregateTotals(lines);
        List<SaleTax> taxes = buildTaxSnapshots(lines);
        return new Result(lines, totals, taxes);
    }

    private LineResult calculateLine(LineInput line, boolean intraState, boolean taxInclusive) {
        requireResolvedTaxContext(line);
        BigDecimal gross = gross(line.quantity(), line.unitPrice());
        rejectDiscountExceedingGross(line.lineNo(), line.discountAmount(), gross);
        BigDecimal taxableBase = money(gross.subtract(nullToZero(line.discountAmount())));

        GstCalculator.LineTax tax = gstCalculator.calculateLine(
                taxableBase, line.gstRate(), line.cessRate(), intraState, taxInclusive);

        BigDecimal taxAmount = tax.totalTax();
        BigDecimal net = money(tax.taxableAmount().add(taxAmount));
        BigDecimal margin = money(net.subtract(nullToZero(line.costAmount())));

        return new LineResult(
                line.lineNo(),
                gross,
                money(nullToZero(line.discountAmount())),
                tax.taxableAmount(),
                taxAmount,
                net,
                money(nullToZero(line.costAmount())),
                margin,
                tax);
    }

    private BigDecimal gross(BigDecimal quantity, BigDecimal unitPrice) {
        return quantity.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
    }

    private void rejectDiscountExceedingGross(Integer lineNo, BigDecimal discount, BigDecimal gross) {
        if (nullToZero(discount).compareTo(gross) > 0) {
            throw new SaleExceptions.InvalidLine("Discount cannot exceed gross amount for line " + lineNo);
        }
    }

    private void requireResolvedTaxContext(LineInput line) {
        if (line.gstRate() == null) {
            throw new SaleExceptions.InvalidLine(
                    "GST rate could not be resolved server-side for line " + line.lineNo());
        }
    }

    private Totals aggregateTotals(List<LineResult> lines) {
        BigDecimal subtotal = sum(lines, LineResult::grossAmount);
        BigDecimal discount = sum(lines, LineResult::discountAmount);
        BigDecimal tax = sum(lines, LineResult::taxAmount);
        BigDecimal grandTotal = sum(lines, LineResult::netAmount);
        return new Totals(money(subtotal), money(discount), money(tax), money(grandTotal));
    }

    /**
     * Emits one tax snapshot row per (component, rate combination) pair. Lines with different
     * GST rates must never share a snapshot: aggregating their bases into a single row would
     * multiply an aggregated base by a single (wrong) rate. Grouping by the line's exact
     * (cgst, sgst, igst, cess) rate combination keeps every row's rate/base/amount internally
     * consistent, so {@code rate * base == amount} holds per row.
     */
    private List<SaleTax> buildTaxSnapshots(List<LineResult> lines) {
        Map<RateKey, RateGroup> groups = new LinkedHashMap<>();
        for (LineResult line : lines) {
            GstCalculator.LineTax tax = line.tax();
            RateKey key = new RateKey(tax.cgstRate(), tax.sgstRate(), tax.igstRate(), tax.cessRate());
            RateGroup group = groups.computeIfAbsent(key, ignored -> new RateGroup());
            group.taxableBase = group.taxableBase.add(line.taxableAmount());
            group.cgst = group.cgst.add(tax.cgst());
            group.sgst = group.sgst.add(tax.sgst());
            group.igst = group.igst.add(tax.igst());
            group.cess = group.cess.add(tax.cess());
        }

        List<SaleTax> snapshots = new ArrayList<>();
        for (Map.Entry<RateKey, RateGroup> entry : groups.entrySet()) {
            RateKey key = entry.getKey();
            RateGroup group = entry.getValue();
            addSnapshot(snapshots, CGST, key.cgstRate(), group.taxableBase, group.cgst);
            addSnapshot(snapshots, SGST, key.sgstRate(), group.taxableBase, group.sgst);
            addSnapshot(snapshots, IGST, key.igstRate(), group.taxableBase, group.igst);
            addSnapshot(snapshots, CESS, key.cessRate(), group.taxableBase, group.cess);
        }
        return snapshots;
    }

    /** Distinct tax rate combination a set of lines shares. */
    private record RateKey(BigDecimal cgstRate, BigDecimal sgstRate, BigDecimal igstRate, BigDecimal cessRate) {}

    /** Aggregated base and component amounts for one rate combination. */
    private static final class RateGroup {
        private BigDecimal taxableBase = zero();
        private BigDecimal cgst = zero();
        private BigDecimal sgst = zero();
        private BigDecimal igst = zero();
        private BigDecimal cess = zero();
    }

    private void addSnapshot(List<SaleTax> snapshots, String component,
                             BigDecimal rate, BigDecimal base, BigDecimal amount) {
        if (amount.signum() == 0) {
            return;
        }
        snapshots.add(new SaleTax(component, component, rate, money(base), money(amount)));
    }

    private boolean isIntraState(String registrationState, String placeOfSupplyState) {
        if (registrationState == null || registrationState.isBlank()
                || placeOfSupplyState == null || placeOfSupplyState.isBlank()) {
            throw new SaleExceptions.Conflict("Registration and place-of-supply states are required");
        }
        return registrationState.trim().equalsIgnoreCase(placeOfSupplyState.trim());
    }

    private BigDecimal sum(List<LineResult> lines, java.util.function.Function<LineResult, BigDecimal> extractor) {
        return lines.stream().map(extractor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal nullToZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Sale-level inputs plus the resolved tax context (states + inclusivity).
     */
    public record Input(
            String registrationState,
            String placeOfSupplyState,
            boolean taxInclusive,
            List<LineInput> lines) {
    }

    /**
     * Per-line inputs. {@code gstRate}/{@code cessRate} are the authoritative,
     * server-resolved rates (see {@code SaleRecalculationService}), never client values.
     */
    public record LineInput(
            Integer lineNo,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal discountAmount,
            BigDecimal costAmount,
            BigDecimal gstRate,
            BigDecimal cessRate) {
    }

    /**
     * Authoritative per-line computed amounts.
     */
    public record LineResult(
            Integer lineNo,
            BigDecimal grossAmount,
            BigDecimal discountAmount,
            BigDecimal taxableAmount,
            BigDecimal taxAmount,
            BigDecimal netAmount,
            BigDecimal costAmount,
            BigDecimal marginAmount,
            GstCalculator.LineTax tax) {
    }

    /**
     * Aggregate sale totals.
     */
    public record Totals(
            BigDecimal subtotal,
            BigDecimal discount,
            BigDecimal tax,
            BigDecimal grandTotal) {
    }

    /**
     * Full result: per-line amounts, aggregate totals, and per-component tax snapshots.
     */
    public record Result(
            List<LineResult> lines,
            Totals totals,
            List<SaleTax> taxes) {
    }
}
