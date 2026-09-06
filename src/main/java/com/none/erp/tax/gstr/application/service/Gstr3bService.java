package com.none.erp.tax.gstr.application.service;

import com.none.erp.tax.gstr.application.dto.GstrDto;
import com.none.erp.tax.gstr.domain.repository.GstrSourceRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Computes the GSTR-3B summary (outward taxable supplies by rate, ITC claimed, net tax payable)
 * from real books data. No persistence: every call re-derives from sales, sale_taxes, and the
 * purchase-side tax columns.
 *
 * <p>Documented gaps (emitted as notes): ITC by rate is not derivable because
 * {@code purchase_invoice_lines} carries the CGST/SGST/IGST amounts but no tax rate column;
 * ITC is therefore reported as head-wise totals only (table 4A aggregate). Net payable is the
 * simple head-wise difference output minus input; head-wise set-off rules (IGST cross
 * utilization order) are not applied.
 */
@Service
public class Gstr3bService {

    private final GstrSourceRepository sourceRepository;

    public Gstr3bService(GstrSourceRepository sourceRepository) {
        this.sourceRepository = sourceRepository;
    }

    public GstrDto.Gstr3bResponse summary(Long organizationId, int month, int year) {
        LocalDate from = LocalDate.of(year, month, 1);
        LocalDate to = from.withDayOfMonth(from.lengthOfMonth());

        // 3.1(a): outward taxable supplies by rate across all stores.
        Map<BigDecimal, Aggregator> byRate = new LinkedHashMap<>();
        for (GstrSourceRepository.OutwardBucket bucket :
                sourceRepository.findOutwardBuckets(organizationId, from, to, false)) {
            byRate.computeIfAbsent(normalize(bucket.gstRate()), k -> new Aggregator())
                    .add(bucket.taxableAmount(), bucket.cgst(), bucket.sgst(), bucket.igst());
        }
        List<GstrDto.OutwardRateRow> outward = byRate.entrySet().stream()
                .map(e -> new GstrDto.OutwardRateRow(e.getKey(), e.getValue().taxable,
                        e.getValue().cgst, e.getValue().sgst, e.getValue().igst))
                .toList();

        BigDecimal totalTaxable = BigDecimal.ZERO;
        BigDecimal totalCgst = BigDecimal.ZERO;
        BigDecimal totalSgst = BigDecimal.ZERO;
        BigDecimal totalIgst = BigDecimal.ZERO;
        for (GstrDto.OutwardRateRow row : outward) {
            totalTaxable = totalTaxable.add(row.taxableValue());
            totalCgst = totalCgst.add(row.cgst());
            totalSgst = totalSgst.add(row.sgst());
            totalIgst = totalIgst.add(row.igst());
        }
        GstrDto.OutwardTotals totals = new GstrDto.OutwardTotals(totalTaxable, totalCgst, totalSgst,
                totalIgst, totalCgst.add(totalSgst).add(totalIgst));

        // 4A: input tax credit from the purchase-side tax columns.
        GstrSourceRepository.ItcTotals itc = sourceRepository.findItcTotals(organizationId, from, to);
        GstrDto.ItcSummary itcSummary = new GstrDto.ItcSummary(itc.invoiceCount(), itc.taxableValue(),
                itc.igst(), itc.cgst(), itc.sgst(), itc.cess());

        // Head-wise net payable: output minus input per tax head.
        BigDecimal netIgst = totalIgst.subtract(itc.igst());
        BigDecimal netCgst = totalCgst.subtract(itc.cgst());
        BigDecimal netSgst = totalSgst.subtract(itc.sgst());
        GstrDto.NetPayable netPayable = new GstrDto.NetPayable(
                totalIgst, totalCgst, totalSgst,
                itc.igst(), itc.cgst(), itc.sgst(),
                netIgst, netCgst, netSgst,
                netIgst.add(netCgst).add(netSgst));

        List<String> notes = new ArrayList<>();
        notes.add("ITC is reported head-wise (4A aggregate): purchase_invoice_lines carries the "
                + "CGST/SGST/IGST amounts but no tax rate, so ITC by rate is not derivable.");
        notes.add("Net payable is a simple output-minus-input difference per head; the statutory "
                + "set-off utilization order is not applied. A negative net is credit carried forward.");
        notes.add("Outward supplies include all completed sales with tax snapshots in the period "
                + "(both B2B and B2C); no adjustments from earlier periods are included.");

        return new GstrDto.Gstr3bResponse(month, year, outward, totals, itcSummary, netPayable, notes);
    }

    private static BigDecimal normalize(BigDecimal rate) {
        return rate == null ? BigDecimal.ZERO : rate.stripTrailingZeros();
    }

    private static final class Aggregator {
        private BigDecimal taxable = BigDecimal.ZERO;
        private BigDecimal cgst = BigDecimal.ZERO;
        private BigDecimal sgst = BigDecimal.ZERO;
        private BigDecimal igst = BigDecimal.ZERO;

        void add(BigDecimal taxable, BigDecimal cgst, BigDecimal sgst, BigDecimal igst) {
            this.taxable = this.taxable.add(nullSafe(taxable));
            this.cgst = this.cgst.add(nullSafe(cgst));
            this.sgst = this.sgst.add(nullSafe(sgst));
            this.igst = this.igst.add(nullSafe(igst));
        }

        private static BigDecimal nullSafe(BigDecimal value) {
            return value == null ? BigDecimal.ZERO : value;
        }
    }
}
