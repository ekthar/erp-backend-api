# Multi-stage build: compile with the JDK + Maven wrapper, run on a slim JRE.
# CI builds this image on every push (see .github/workflows/backend-ci.yml);
# no registry push happens there, deployment tooling owns the actual push.

# ---- Build stage ----
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace

# Copy only the wrapper and the POM first so Docker layer caching keeps the
# resolved dependency tree across source-only changes (the dependency:go-offline
# layer is invalidated only when pom.xml or the wrapper itself changes).
COPY pom.xml mvnw ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw -B -q -DskipTests dependency:go-offline

COPY src src
RUN ./mvnw -B -q -DskipTests package

# ---- Runtime stage ----
FROM eclipse-temurin:25-jre
WORKDIR /app

# Dedicated non-root user; the application only needs to read its own jar.
RUN useradd --system --uid 1001 --shell /usr/sbin/nologin appuser

COPY --from=build /workspace/target/*.jar /app.jar

USER appuser
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app.jar"]
