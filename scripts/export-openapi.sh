#!/usr/bin/env bash
# Exports the OpenAPI contract to openapi.json at the repo root so frontend SDK
# codegen can run without a live backend. Boots the application context against
# Testcontainers (requires Docker) and serializes springdoc's spec builder output.
# Falls back to the offline export (no Docker needed) when Testcontainers is
# unavailable; both paths use the same springdoc scanner over the same controllers.
set -euo pipefail
cd "$(dirname "$0")/.."

if ./mvnw -q test -Dtest=ExportOpenApiTest -Dsurefire.failIfNoSpecifiedTests=false; then
  cp target/openapi.json openapi.json
else
  echo "Docker-backed export unavailable; falling back to the offline export."
  ./mvnw -q test -Dtest=OfflineOpenApiExportTest -Dsurefire.failIfNoSpecifiedTests=false
  cp target/openapi-offline.json openapi.json
fi
echo "Wrote openapi.json ($(wc -c < openapi.json | tr -d ' ') bytes)"
