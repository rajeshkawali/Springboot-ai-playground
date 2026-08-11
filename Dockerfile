# syntax=docker/dockerfile:1

# --- Build stage --------------------------------------------------------
# Uses the project's own Maven wrapper (no separate maven:* base image needed) and layers
# the dependency download below the source copy, so editing src/ doesn't invalidate the
# (much slower) dependency-resolution layer on a rebuild.
FROM eclipse-temurin:25-jdk-jammy AS build
WORKDIR /workspace

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline

COPY src/ src/
RUN ./mvnw -B -q -DskipTests package && \
    mv target/*.jar target/app.jar

# --- Runtime stage -------------------------------------------------------
# A JRE (not JDK) image, and a non-root user - this stage has none of the build tooling
# or source, only the built jar.
FROM eclipse-temurin:25-jre-jammy
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 1000 --create-home appuser
WORKDIR /app
COPY --from=build /workspace/target/app.jar app.jar
USER appuser

EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=40s --retries=5 \
    CMD curl -sf http://localhost:8080/actuator/health/readiness || exit 1

ENTRYPOINT ["java", "-jar", "app.jar"]
