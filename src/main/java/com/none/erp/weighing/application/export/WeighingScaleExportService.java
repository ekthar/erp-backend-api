package com.none.erp.weighing.application.export;

import com.none.erp.product.contract.ProductContract;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Produces the comma-separated text document loaded onto the weighing scale (PR issue #66).
 *
 * <p>Only products flagged {@code weigh_in_product} are exported, sourced through the
 * product module's contract. The concrete {@link WeighingScaleColumnSet} is intentionally
 * not wired yet: the vendor's column list and order will be provided separately, and
 * nothing about the scale format is assumed beyond "comma-separated text". One product
 * per line, values joined with commas in the column set's declared order.
 */
@Service
public class WeighingScaleExportService {

    private final ProductContract productContract;

    public WeighingScaleExportService(ProductContract productContract) {
        this.productContract = productContract;
    }

    public String export(Long organizationId, WeighingScaleColumnSet columnSet) {
        Objects.requireNonNull(columnSet, "A weighing-scale column set is required");
        validateColumnSet(columnSet);
        List<ProductContract.WeighInProduct> products = productContract.findWeighInProducts(organizationId);
        return products.stream()
                .map(columnSet::fields)
                .map(fields -> String.join(",", fields))
                .collect(Collectors.joining("\n"));
    }

    private void validateColumnSet(WeighingScaleColumnSet columnSet) {
        int width = columnSet.columns().size();
        if (width == 0) {
            throw new IllegalStateException("The weighing-scale column specification is empty");
        }
    }
}
