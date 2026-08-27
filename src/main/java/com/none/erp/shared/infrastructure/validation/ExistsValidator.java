package com.none.erp.shared.infrastructure.validation;

import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Component
public class ExistsValidator implements ConstraintValidator<Exists, Long> {

    private final DSLContext dsl;

    private String tableName;
    private String columnName;
    private boolean organizationScoped;

    public ExistsValidator(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public void initialize(Exists constraint) {
        this.tableName = constraint.table();
        this.columnName = constraint.column();
        this.organizationScoped = constraint.organizationScoped();
    }

    @Override
    public boolean isValid(Long value, ConstraintValidatorContext context) {
        // Nullness is the responsibility of @NotNull; @Exists only checks existence when a value is present.
        if (value == null) {
            return true;
        }
        Condition condition = field(columnName, Long.class).eq(value);
        if (organizationScoped) {
            Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
            // A null effective organization means a super administrator operating across tenants:
            // fall back to a plain existence check. A non-null value keeps the check tenant-safe.
            if (organizationId != null) {
                condition = condition.and(field("organization_id", Long.class).eq(organizationId));
            }
        }
        // Database failures are infrastructure problems, not validation results: let them
        // propagate so they surface as a 5xx instead of a misleading "does not exist" 400.
        return dsl.fetchExists(selectOne()
                .from(table(tableName))
                .where(condition));
    }
}
