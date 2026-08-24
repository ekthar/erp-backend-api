package com.none.erp.shared.infrastructure.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.*;

@Documented
@Constraint(validatedBy = ExistsValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface Exists {

    String message() default "The referenced resource does not exist";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    /**
     * The table name to check against (e.g., "warehouses", "stores").
     */
    String table();

    /**
     * The column name (defaults to "id").
     */
    String column() default "id";
}