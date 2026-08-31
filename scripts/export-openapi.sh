#!/usr/bin/env bash
# Exports the OpenAPI contract to openapi.json at the repo root so frontend SDK
# codegen can run without a live backend. Boots the application context against
# Testcontainers (requires Docker) and serializes springdoc's spec builder output.
set -euo pipefail
cd "$(dirname "$0")/.."

./mvnw -q test -Dtest=ExportOpenApiTest -Dsurefire.failIfNoSpecifiedTests=false

cp target/openapi.json openapi.json
echo "Wrote openapi.json ($(wc -c < openapi.json | tr -d ' ') bytes)"

