package com.none.erp.shared.infrastructure.validation;

import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class ExistsValidator implements ConstraintValidator<Exists, Object> {

    @Autowired
    private DSLContext dsl;

    private String tableName;
    private String columnName;

    @Override
    public void initialize(Exists constraintAnnotation) {
        this.tableName = constraintAnnotation.table();
        this.columnName = constraintAnnotation.column();
    }

    @Override
    public boolean isValid(Object value, ConstraintValidatorContext context) {
        // Null values are valid (use @NotNull separately if required)
        if (value == null) {
            return true;
        }

        var table = DSL.table(DSL.name(tableName));
        var column = DSL.field(DSL.name(columnName));

        var query = dsl.selectOne()
                .from(table)
                .where(column.eq(value));

        // Enforce tenant isolation if the current user operates within an organization
        Long effectiveOrgId = CurrentUserContext.getEffectiveOrganizationId();
        if (effectiveOrgId != null) {
            query.and(DSL.field(DSL.name("organization_id")).eq(effectiveOrgId));
        }

        return dsl.fetchExists(query);
    }
}