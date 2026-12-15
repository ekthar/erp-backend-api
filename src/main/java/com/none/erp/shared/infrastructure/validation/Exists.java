package com.none.erp.shared.infrastructure.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.*;

@Documented
@Constraint(validatedBy = ExistsValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface Exists {
    String table();
    String column() default "id";
    /** When true (default), the existence check is additionally scoped by organization_id
        using the current user's effective organization. Set false for global tables. */
    boolean organizationScoped() default true;
    String message() default "Referenced entity does not exist";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
