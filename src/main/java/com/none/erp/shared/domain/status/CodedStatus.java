package com.none.erp.shared.domain.status;

/**
 * Contract implemented by lifecycle status enums whose in-memory value maps to a
 * stable persisted string code. The {@link #code()} value is what is written to the
 * database and emitted on the JSON contract, so it must remain byte-for-byte stable
 * across refactors even if the enum constant name changes.
 */
public interface CodedStatus {

    /**
     * The stable persisted/serialized code for this status. For every lifecycle in the
     * system today this equals the enum constant {@code name()}.
     */
    String code();
}
