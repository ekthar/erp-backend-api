package com.none.erp;

import io.swagger.v3.core.util.Json;
import org.junit.jupiter.api.Test;
import org.springdoc.webmvc.api.OpenApiWebMvcResource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Offline variant of {@link ExportOpenApiTest} for environments without Docker.
 *
 * <p>Boots the full application context against unreachable infrastructure (Flyway/JPA
 * disabled, fail-deferred Hikari pool, lazy Lettuce): enough for springdoc's spec builder to
 * scan every {@code @RestController}, which never touches the database. Writes
 * {@code target/openapi-offline.json} for diffing against the committed contract before
 * promoting it to {@code openapi.json}.</p>
 */
@SpringBootTest(properties = {
        "spring.flyway.enabled=false",
        "spring.datasource.url=jdbc:postgresql://localhost:1/unused",
        "spring.datasource.username=unused",
        "spring.datasource.password=unused",
        "spring.datasource.hikari.initialization-fail-timeout=0",
        "spring.datasource.hikari.maximum-pool-size=1",
        "spring.datasource.hikari.connection-timeout=3000",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.autoconfigure.exclude="
                + "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration,"
                + "org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration,"
                + "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration",
        "jwt.secret=offline-export-only-secret-key-minimum-32-chars"
})
class OfflineOpenApiExportTest {

    static {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    @Autowired
    private OpenApiWebMvcResource openApiResource;

    @Test
    void exportsOpenApiContractOffline() throws Exception {
        byte[] body = openApiResource.openapiJson(
                new MockHttpServletRequest(), "/v3/api-docs", Locale.getDefault());
        // Validate it is well-formed JSON before persisting.
        Json.mapper().readTree(body);
        Path target = Path.of("target", "openapi-offline.json");
        Files.createDirectories(target.getParent());
        Files.write(target, body);
    }
}
