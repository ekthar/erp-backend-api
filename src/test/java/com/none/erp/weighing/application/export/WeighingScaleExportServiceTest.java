package com.none.erp.weighing.application.export;

import com.none.erp.product.contract.ProductContract;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * PR issue #66 preparation: the scale export renders comma-separated text over exactly the
 * weigh-in products, with the column specification fully pluggable (the vendor's columns
 * and order are pending, so the tests stand in for a future concrete column set).
 */
class WeighingScaleExportServiceTest {

    private final ProductContract productContract = Mockito.mock(ProductContract.class);
    private final WeighingScaleExportService service = new WeighingScaleExportService(productContract);

    @Test
    void rendersOneCommaSeparatedLinePerWeighInProductInTheColumnOrder() {
        when(productContract.findWeighInProducts(42L)).thenReturn(List.of(
                new ProductContract.WeighInProduct(1L, "SKU-1", "Tomatoes"),
                new ProductContract.WeighInProduct(2L, "SKU-2", "Onions")));

        WeighingScaleColumnSet columns = new WeighingScaleColumnSet() {
            @Override
            public List<String> columns() {
                return List.of("sku", "name");
            }

            @Override
            public List<String> fields(ProductContract.WeighInProduct product) {
                return List.of(product.sku(), product.name());
            }
        };

        assertThat(service.export(42L, columns))
                .isEqualTo("SKU-1,Tomatoes\nSKU-2,Onions");
    }

    @Test
    void rejectsAnEmptyColumnSpecificationInsteadOfInventingOne() {
        when(productContract.findWeighInProducts(42L)).thenReturn(List.of(
                new ProductContract.WeighInProduct(1L, "SKU-1", "Tomatoes")));

        WeighingScaleColumnSet empty = new WeighingScaleColumnSet() {
            @Override
            public List<String> columns() {
                return List.of();
            }

            @Override
            public List<String> fields(ProductContract.WeighInProduct product) {
                return List.of();
            }
        };

        assertThatThrownBy(() -> service.export(42L, empty))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("column specification is empty");
    }

    @Test
    void exportsNothingWhenNoProductIsFlaggedForWeighIn() {
        when(productContract.findWeighInProducts(42L)).thenReturn(List.of());

        WeighingScaleColumnSet columns = new WeighingScaleColumnSet() {
            @Override
            public List<String> columns() {
                return List.of("sku");
            }

            @Override
            public List<String> fields(ProductContract.WeighInProduct product) {
                return List.of(product.sku());
            }
        };

        assertThat(service.export(42L, columns)).isEmpty();
    }
}
