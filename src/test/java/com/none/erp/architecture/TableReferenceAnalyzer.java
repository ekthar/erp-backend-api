package com.none.erp.architecture;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reusable analyzer that discovers jOOQ {@code table("...")} references in Java source text,
 * classifies each as a READ or WRITE, and resolves them against a table-ownership map and a
 * documented cross-module allowlist.
 *
 * <p>It is deliberately source-text based (not type-based) because jOOQ table names are plain
 * string literals that ArchUnit's bytecode analysis cannot inspect. Both the real filesystem
 * scan and the synthetic negative test drive the same methods here.
 */
final class TableReferenceAnalyzer {

    /** Tables every module may READ by design (multi-tenant scoping references). */
    static final Set<String> SHARED_REFERENCE = Set.of("stores", "warehouses", "organizations");

    private static final Pattern WRITE =
            Pattern.compile("(?:insertInto|update|deleteFrom)\\s*\\(\\s*table\\(\"([a-z0-9_]+)\"\\)");
    private static final Pattern ANY_REFERENCE =
            Pattern.compile("table\\(\"([a-z0-9_]+)\"\\)");

    enum Access { READ, WRITE }

    record TableReference(String module, String table, Access access) {
    }

    record Violation(String module, String table, String owner, Access access, String detail) {
        @Override
        public String toString() {
            return access + " " + module + " -> " + table + " (owned by " + owner + "): " + detail;
        }
    }

    /**
     * Extracts the set of table references made by {@code moduleName} within a single source text.
     * A table is reported as WRITE if it appears inside an insertInto/update/deleteFrom construct,
     * otherwise READ. When a table is both written and read in the same source, WRITE wins.
     */
    Set<TableReference> analyze(String moduleName, String sourceText) {
        Set<String> writes = new LinkedHashSet<>();
        Matcher writeMatcher = WRITE.matcher(sourceText);
        while (writeMatcher.find()) {
            writes.add(writeMatcher.group(1));
        }

        Set<String> reads = new LinkedHashSet<>();
        Matcher anyMatcher = ANY_REFERENCE.matcher(sourceText);
        while (anyMatcher.find()) {
            String table = anyMatcher.group(1);
            if (!writes.contains(table)) {
                reads.add(table);
            }
        }

        Set<TableReference> references = new LinkedHashSet<>();
        for (String table : writes) {
            references.add(new TableReference(moduleName, table, Access.WRITE));
        }
        for (String table : reads) {
            references.add(new TableReference(moduleName, table, Access.READ));
        }
        return references;
    }

    /**
     * Resolves each reference against ownership and allowlist rules, returning the violations.
     * A reference is legal when: the module owns the table; the table is a shared reference and
     * the access is a READ; or the (consumerModule, table) pair is allowlisted for that access.
     * A cross-module WRITE is only tolerated when explicitly allowlisted with write intent; a
     * read-only allowlist entry never clears a WRITE.
     */
    List<Violation> findViolations(Iterable<TableReference> references,
                                   OwnershipMap ownership,
                                   Allowlist allowlist) {
        List<Violation> violations = new ArrayList<>();
        for (TableReference reference : references) {
            Set<String> owners = ownership.ownersOf(reference.table());
            if (owners.isEmpty()) {
                violations.add(new Violation(reference.module(), reference.table(), "<unknown>",
                        reference.access(), "table has no owner in the ownership map"));
                continue;
            }
            if (owners.contains(reference.module())) {
                continue;
            }
            if (reference.access() == Access.READ && SHARED_REFERENCE.contains(reference.table())) {
                continue;
            }
            if (allowlist.isAllowed(reference.module(), reference.table(), reference.access())) {
                continue;
            }
            String owner = String.join(",", owners);
            String detail = reference.access() == Access.WRITE
                    ? "cross-module WRITE to a table owned by another module"
                    : "cross-module READ not present in the boundary allowlist";
            violations.add(new Violation(reference.module(), reference.table(), owner,
                    reference.access(), detail));
        }
        return violations;
    }
}
