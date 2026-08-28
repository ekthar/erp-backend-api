package com.none.erp.shared.migration;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards the Flyway migration set against the two mistakes that silently break a deployment:
 * a filename that Flyway cannot parse, and two migrations that claim the same version.
 * A duplicate version means one migration is dropped without warning, so this runs as a
 * plain unit test (no Spring context, no Docker) and fails fast in every build.
 */
class FlywayMigrationVersionUniquenessTest {
    private static final Path MIGRATION_DIRECTORY = Path.of("src", "main", "resources", "db", "migration");
    private static final Pattern MIGRATION_FILE = Pattern.compile("^V(\\d+)__[A-Za-z0-9_]+\\.sql$");

    @Test
    void everyMigrationFilenameFollowsTheVersionedNamingConvention() {
        List<String> invalid = migrationFilenames().stream()
                .filter(name -> !MIGRATION_FILE.matcher(name).matches())
                .toList();

        assertThat(invalid)
                .as("migrations must be named V<digits>__<name>.sql")
                .isEmpty();
    }

    @Test
    void noTwoMigrationsShareAVersion() {
        Map<String, List<String>> byVersion = migrationFilenames().stream()
                .collect(Collectors.groupingBy(this::versionOf));

        List<String> duplicated = byVersion.entrySet().stream()
                .filter(entry -> entry.getValue().size() > 1)
                .map(entry -> "V" + entry.getKey() + " -> " + entry.getValue())
                .toList();

        assertThat(duplicated)
                .as("each Flyway version prefix must belong to exactly one migration")
                .isEmpty();
    }

    private String versionOf(String filename) {
        Matcher matcher = MIGRATION_FILE.matcher(filename);
        if (!matcher.matches()) {
            throw new IllegalStateException("unparsable migration filename: " + filename);
        }
        return matcher.group(1);
    }

    /**
     * Reads the versioned migration source of truth rather than the compiled classpath, so a stale
     * {@code target/classes} copy left by an earlier branch checkout cannot mask or invent a duplicate.
     */
    private List<String> migrationFilenames() {
        assertThat(MIGRATION_DIRECTORY)
                .as("migration directory " + MIGRATION_DIRECTORY + " must exist")
                .isDirectory();
        try (Stream<Path> files = Files.list(MIGRATION_DIRECTORY)) {
            List<String> names = files
                    .filter(Files::isRegularFile)
                    .map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(".sql"))
                    .toList();
            assertThat(names).as("no migrations discovered under " + MIGRATION_DIRECTORY).isNotEmpty();
            return names;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
