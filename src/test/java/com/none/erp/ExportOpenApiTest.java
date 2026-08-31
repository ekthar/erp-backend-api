package com.none.erp;

import io.swagger.v3.core.util.Json;
import org.junit.jupiter.api.Test;
import org.springdoc.webmvc.api.OpenApiWebMvcResource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.UUID;

/**
 * Exports the OpenAPI contract so frontend SDK codegen can consume the committed
 * root {@code openapi.json} without running the backend. Writes
 * {@code target/openapi.json}; {@code scripts/export-openapi.sh} copies it to the
 * repo root.
 *
 * <p>Run explicitly via {@code ./mvnw test -Dtest=ExportOpenApiTest} (needs Docker
 * for the Testcontainers backing services).</p>
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ExportOpenApiTest {

    @Autowired
    private OpenApiWebMvcResource openApiResource;

    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> UUID.randomUUID() + UUID.randomUUID().toString());
    }

    @Test
    void exportsOpenApiContract() throws Exception {
        // OpenApiWebMvcResource is springdoc's spec builder: it scans every
        // @RestController and produces the full contract, unlike the custom
        // OpenAPI bean from OpenApiConfig which only carries info/security.
        byte[] body = openApiResource.openapiJson(new MockHttpServletRequest(), "/v3/api-docs", Locale.getDefault());
        Path target = Path.of("target", "openapi.json");
        Files.createDirectories(target.getParent());
        Files.write(target, body);
    }
}
