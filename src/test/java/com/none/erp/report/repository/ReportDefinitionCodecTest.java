package com.none.erp.report.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.report.domain.Aggregation;
import com.none.erp.report.domain.FilterOperator;
import com.none.erp.report.domain.ReportDefinition;
import com.none.erp.report.domain.SortDirection;
import com.none.erp.report.domain.TimeBucketGranularity;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Round-trips a {@link ReportDefinition} through the JSONB codec to prove the
 * stored payload deserializes back into an equivalent definition (the shape saved
 * in {@code report_definitions.definition}).
 */
class ReportDefinitionCodecTest {

    private final ReportDefinitionCodec codec = new ReportDefinitionCodec(new ObjectMapper());

    @Test
    void serializesAndDeserializesFullDefinition() {
        ReportDefinition original = ReportDefinition.builder("sales_daily")
                .dimension("store_id")
                .timeBucket(TimeBucketGranularity.MONTH)
                .measure("net_amount", Aggregation.SUM)
                .measure("sale_count", Aggregation.COUNT)
                .filter("store_id", FilterOperator.EQ, 5L)
                .sort("net_amount", SortDirection.DESC)
                .pagination(1, 50)
                .build();

        ReportDefinition roundTripped = codec.deserialize(codec.serialize(original));

        assertThat(roundTripped.dataSource()).isEqualTo("sales_daily");
        assertThat(roundTripped.measures()).hasSize(2);
        assertThat(roundTripped.dimensions()).hasSize(1);
        assertThat(roundTripped.filters()).hasSize(1);
        assertThat(roundTripped.filters().get(0).operator()).isEqualTo(FilterOperator.EQ);
        assertThat(roundTripped.timeBucket().granularity()).isEqualTo(TimeBucketGranularity.MONTH);
        assertThat(roundTripped.sorts().get(0).direction()).isEqualTo(SortDirection.DESC);
        assertThat(roundTripped.pagination().page()).isEqualTo(1);
        assertThat(roundTripped.pagination().size()).isEqualTo(50);
    }
}
