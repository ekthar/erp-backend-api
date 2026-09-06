# Multi-stage build for container hosts (Render / Koyeb / Fly general template).
# Build:  docker build -t erp-backend .
# Run:    docker run --rm -p 8080:8080 --env-file .env erp-backend

FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /build
# Layer-cache dependencies across image builds.
COPY pom.xml .
RUN ./mvnw -q -B dependency:go-offline
COPY src ./src
RUN ./mvnw -q -B -DskipTests package

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
RUN addgroup -S erp && adduser -S erp -G erp
USER erp
COPY --from=build /build/target/erp-backend-*.jar app.jar
EXPOSE 8080
# Render/Koyeb route health checks here; the app serves on $PORT when the host
# injects one (SERVER_PORT overrides the default 8080).
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
