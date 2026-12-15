package com.none.erp.report.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReportEnumsTest {

    @Test
    void aggregationCodeEqualsName() {
        for (Aggregation aggregation : Aggregation.values()) {
            assertThat(aggregation.code()).isEqualTo(aggregation.name());
            assertThat(Aggregation.fromCode(aggregation.name().toLowerCase())).isEqualTo(aggregation);
        }
    }

    @Test
    void filterOperatorArityIsDeclared() {
        assertThat(FilterOperator.EQ.expectedArgs()).isEqualTo(1);
        assertThat(FilterOperator.BETWEEN.expectedArgs()).isEqualTo(2);
        assertThat(FilterOperator.DATE_RANGE.expectedArgs()).isEqualTo(2);
        assertThat(FilterOperator.IN.isVariableLength()).isTrue();
    }

    @Test
    void timeBucketGranularityMapsToDatePart() {
        assertThat(TimeBucketGranularity.DAY.datePart()).isEqualTo("day");
        assertThat(TimeBucketGranularity.WEEK.datePart()).isEqualTo("week");
        assertThat(TimeBucketGranularity.MONTH.datePart()).isEqualTo("month");
        assertThat(TimeBucketGranularity.QUARTER.datePart()).isEqualTo("quarter");
        assertThat(TimeBucketGranularity.YEAR.datePart()).isEqualTo("year");
    }

    @Test
    void unknownCodesRejected() {
        assertThatThrownBy(() -> Aggregation.fromCode("BOGUS")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FilterOperator.fromCode("BOGUS")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TimeBucketGranularity.fromCode("BOGUS")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SortDirection.fromCode("BOGUS")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reportVisibilityTransitionMatrix() {
        assertThat(ReportVisibility.PRIVATE.canTransitionTo(ReportVisibility.ORG_SHARED)).isTrue();
        assertThat(ReportVisibility.PRIVATE.canTransitionTo(ReportVisibility.ARCHIVED)).isTrue();
        assertThat(ReportVisibility.ORG_SHARED.canTransitionTo(ReportVisibility.PRIVATE)).isTrue();
        assertThat(ReportVisibility.ARCHIVED.canTransitionTo(ReportVisibility.ORG_SHARED)).isFalse();
        assertThat(ReportVisibility.PRIVATE.canTransitionTo(ReportVisibility.PRIVATE)).isFalse();
        assertThat(ReportVisibility.PRIVATE.canTransitionTo(null)).isFalse();
    }

    @Test
    void measureSpecDerivesDeterministicAlias() {
        assertThat(new MeasureSpec("net_amount", Aggregation.SUM).resolvedAlias()).isEqualTo("sum_net_amount");
        assertThat(new MeasureSpec("net_amount", Aggregation.AVG, "custom").resolvedAlias()).isEqualTo("custom");
    }

    @Test
    void definitionRejectsBlankDataSource() {
        assertThatThrownBy(() -> new ReportDefinition("", null, null, null, null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
