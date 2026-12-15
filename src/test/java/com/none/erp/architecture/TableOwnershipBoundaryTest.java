package com.none.erp.architecture;

import com.none.erp.architecture.TableReferenceAnalyzer.Access;
import com.none.erp.architecture.TableReferenceAnalyzer.TableReference;
import com.none.erp.architecture.TableReferenceAnalyzer.Violation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Mechanical guard proving no module's jOOQ repositories reference another module's tables
 * unless explicitly allowlisted. This is a plain JUnit 5 unit test: no Spring context, no Docker.
 *
 * <p>It scans every {@code .java} file under {@code src/main/java/com/none/erp/<module>} for
 * {@code table("...")} literals, resolves each against {@link OwnershipMap} and {@link Allowlist},
 * and fails if any un-allowlisted cross-module reference (or cross-module WRITE) is found.
 */
class TableOwnershipBoundaryTest {

    private static final Path SOURCE_ROOT = Path.of("src/main/java/com/none/erp");
    private static final String OWNERSHIP_RESOURCE = "architecture/module-table-ownership.properties";
    private static final String ALLOWLIST_RESOURCE = "architecture/module-table-boundary-allowlist.properties";
    private static final String SHARED_MODULE = "shared";

    private final TableReferenceAnalyzer analyzer = new TableReferenceAnalyzer();

    @Test
    void noModuleReferencesAnotherModulesTablesOutsideTheAllowlist() {
        OwnershipMap ownership = OwnershipMap.load(OWNERSHIP_RESOURCE);
        Allowlist allowlist = Allowlist.load(ALLOWLIST_RESOURCE);

        List<TableReference> references = scanRealSource();
        List<Violation> violations = analyzer.findViolations(references, ownership, allowlist);

        assertThat(violations)
                .withFailMessage(() -> "Cross-module table boundary violations detected:\n"
                        + violations.stream().map(Violation::toString).reduce("", (a, b) -> a + "  - " + b + "\n")
                        + "Either route the access through a *Contract owned by the target module, "
                        + "or add a documented line to " + ALLOWLIST_RESOURCE + ".")
                .isEmpty();
    }

    @Test
    void purchasingModuleHasNoAccountingWriteReferences() {
        List<TableReference> references = scanModule("purchasing");
        List<TableReference> accountingWrites = references.stream()
                .filter(reference -> reference.access() == Access.WRITE)
                .filter(reference -> reference.table().equals("journal_entries")
                        || reference.table().equals("journal_entry_lines")
                        || reference.table().equals("accounts_payable")
                        || reference.table().equals("accounts"))
                .toList();

        assertThat(accountingWrites)
                .withFailMessage("purchasing must not WRITE accounting-owned tables after the "
                        + "AccountingPostingContract extraction, but found: " + accountingWrites)
                .isEmpty();
    }

    @Test
    void analyzerFlagsASyntheticCrossModuleWrite() {
        OwnershipMap ownership = OwnershipMap.load(OWNERSHIP_RESOURCE);
        Allowlist allowlist = Allowlist.load(ALLOWLIST_RESOURCE);

        String syntheticSource = "dsl.insertInto(table(\"accounts\")).set(field(\"id\"), 1L).execute();";
        var references = analyzer.analyze("pricing", syntheticSource);
        List<Violation> violations = analyzer.findViolations(references, ownership, allowlist);

        assertThat(violations)
                .withFailMessage("The guard must flag a synthetic cross-module write pricing -> accounts")
                .hasSize(1);
        Violation violation = violations.get(0);
        assertThat(violation.module()).isEqualTo("pricing");
        assertThat(violation.table()).isEqualTo("accounts");
        assertThat(violation.owner()).isEqualTo("accounting");
        assertThat(violation.access()).isEqualTo(Access.WRITE);
    }

    @Test
    void writeToAReadOnlyAllowlistedTableIsAViolationWhileReadPasses() {
        // Regression guard for the allowlist access dimension: sale.payment_methods is allowlisted
        // for READ only (a method lookup), whereas sale.payments carries explicit .write intent.
        // A WRITE to the read-only table must be flagged; a READ of the same table must pass.
        OwnershipMap ownership = OwnershipMap.load(OWNERSHIP_RESOURCE);
        Allowlist allowlist = Allowlist.load(ALLOWLIST_RESOURCE);

        Violation writeViolation = analyzer.findViolations(
                        List.of(new TableReference("sale", "payment_methods", Access.WRITE)),
                        ownership, allowlist)
                .stream().findFirst().orElse(null);
        assertThat(writeViolation)
                .withFailMessage("A WRITE to a read-only allowlisted table must be a violation")
                .isNotNull();
        assertThat(writeViolation.module()).isEqualTo("sale");
        assertThat(writeViolation.table()).isEqualTo("payment_methods");
        assertThat(writeViolation.owner()).isEqualTo("payment");
        assertThat(writeViolation.access()).isEqualTo(Access.WRITE);

        List<Violation> readViolations = analyzer.findViolations(
                List.of(new TableReference("sale", "payment_methods", Access.READ)),
                ownership, allowlist);
        assertThat(readViolations)
                .withFailMessage("A READ of a read-allowlisted table must pass")
                .isEmpty();

        // And the converse: a .write entry also satisfies a READ of that table.
        List<Violation> writeEntryReadViolations = analyzer.findViolations(
                List.of(new TableReference("sale", "payments", Access.READ)),
                ownership, allowlist);
        assertThat(writeEntryReadViolations)
                .withFailMessage("A READ of a write-allowlisted table must pass (write implies read)")
                .isEmpty();
    }

    @Test
    void analyzerAcceptsASharedReferenceRead() {
        OwnershipMap ownership = OwnershipMap.load(OWNERSHIP_RESOURCE);
        Allowlist allowlist = Allowlist.load(ALLOWLIST_RESOURCE);

        String syntheticSource = "dsl.selectOne().from(table(\"stores\")).where(field(\"id\").eq(1L));";
        var references = analyzer.analyze("pricing", syntheticSource);
        List<Violation> violations = analyzer.findViolations(references, ownership, allowlist);

        assertThat(violations)
                .withFailMessage("A shared-reference READ (pricing -> stores) must be tolerated")
                .isEmpty();
    }

    private List<TableReference> scanRealSource() {
        List<TableReference> references = new ArrayList<>();
        try (Stream<Path> modules = Files.list(SOURCE_ROOT)) {
            modules.filter(Files::isDirectory)
                    .map(path -> path.getFileName().toString())
                    .filter(module -> !module.equals(SHARED_MODULE))
                    .sorted()
                    .forEach(module -> references.addAll(scanModule(module)));
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to scan " + SOURCE_ROOT, e);
        }
        return references;
    }

    private List<TableReference> scanModule(String module) {
        Path moduleDir = SOURCE_ROOT.resolve(module);
        List<TableReference> references = new ArrayList<>();
        try (Stream<Path> files = Files.walk(moduleDir)) {
            files.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".java"))
                    .forEach(path -> references.addAll(analyzer.analyze(module, readFile(path))));
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to scan module " + module, e);
        }
        return references;
    }

    private String readFile(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to read " + path, e);
        }
    }
}
