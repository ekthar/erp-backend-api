package com.none.erp.architecture;

import com.none.erp.architecture.TableReferenceAnalyzer.Access;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * Documented set of allowed cross-module references, keyed by {@code consumerModule.tableName}
 * with an optional access qualifier so that a cross-module WRITE requires a stronger, explicit
 * opt-in than a READ.
 *
 * <p>File format (each value is a human-readable justification naming the owning epic):
 * <ul>
 *   <li>{@code module.table=REASON} &mdash; a bare entry allows a cross-module READ only.</li>
 *   <li>{@code module.table.read=REASON} &mdash; explicit READ intent (equivalent to the bare form).</li>
 *   <li>{@code module.table.write=REASON} &mdash; explicit WRITE intent; a write entry also satisfies
 *       a READ of the same table (a writer necessarily reads), so a separate read line is not
 *       required alongside a write line.</li>
 * </ul>
 *
 * <p>The headline guarantee of the boundary guard is that cross-module WRITEs are only tolerated
 * when explicitly allowlisted. A plain read entry therefore never clears a WRITE: promoting a
 * read allowance to a write allowance always requires editing the allowlist to add the
 * {@code .write} marker, which surfaces in review.
 */
final class Allowlist {

    /** Granted access mode for a single {@code module.table} pair. */
    private enum Grant {
        READ,
        WRITE;

        boolean permits(Access access) {
            // A WRITE grant permits both WRITE and READ; a READ grant permits only READ.
            return this == WRITE || access == Access.READ;
        }
    }

    private final Map<String, Grant> grants;

    private Allowlist(Map<String, Grant> grants) {
        this.grants = grants;
    }

    static Allowlist load(String resourcePath) {
        Properties properties = new Properties();
        try (InputStream in = Allowlist.class.getClassLoader().getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IllegalStateException("Missing test resource: " + resourcePath);
            }
            properties.load(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to load " + resourcePath, e);
        }

        Map<String, Grant> parsed = new LinkedHashMap<>();
        for (String rawKey : properties.stringPropertyNames()) {
            ParsedKey key = ParsedKey.parse(rawKey);
            // WRITE outranks READ when both are declared for the same pair.
            parsed.merge(key.pair(), key.grant(),
                    (existing, incoming) -> existing == Grant.WRITE || incoming == Grant.WRITE
                            ? Grant.WRITE : Grant.READ);
        }
        return new Allowlist(parsed);
    }

    /**
     * Returns whether the {@code consumerModule -> table} reference is allowlisted for the given
     * access. A READ is cleared by a read or write entry; a WRITE is cleared only by a write entry.
     */
    boolean isAllowed(String module, String table, Access access) {
        Grant grant = grants.get(module + "." + table);
        return grant != null && grant.permits(access);
    }

    Set<String> pairs() {
        return Set.copyOf(grants.keySet());
    }

    /**
     * A parsed allowlist key: the {@code module.table} pair plus the access {@link Grant} it
     * declares. An optional trailing {@code .read} / {@code .write} segment selects the grant;
     * absent, the entry is a READ.
     */
    private record ParsedKey(String pair, Grant grant) {

        static ParsedKey parse(String rawKey) {
            String lower = rawKey.toLowerCase();
            if (lower.endsWith(".write")) {
                return new ParsedKey(rawKey.substring(0, rawKey.length() - ".write".length()), Grant.WRITE);
            }
            if (lower.endsWith(".read")) {
                return new ParsedKey(rawKey.substring(0, rawKey.length() - ".read".length()), Grant.READ);
            }
            return new ParsedKey(rawKey, Grant.READ);
        }
    }
}
