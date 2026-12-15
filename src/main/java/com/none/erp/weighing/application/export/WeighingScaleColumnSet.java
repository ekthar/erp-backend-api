package com.none.erp.weighing.application.export;

import com.none.erp.product.contract.ProductContract;

import java.util.List;

/**
 * Column specification for the weighing-scale export (PR issue #66).
 *
 * <p>The scale vendor's required product columns and their order are deliberately NOT
 * invented here: they will be provided separately. When they arrive, implement this
 * interface (a single Spring bean) and hand it to
 * {@link WeighingScaleExportService#export(Long, WeighingScaleColumnSet)} — that is the
 * only extension point the export needs. Every column value must be renderable as plain
 * comma-separated text, as the scale consumes a flat text document.
 */
public interface WeighingScaleColumnSet {

    /** The exported columns, in the exact order the scale expects them. */
    List<String> columns();

    /** The values for one product, positionally matching {@link #columns()}. */
    List<String> fields(ProductContract.WeighInProduct product);
}
