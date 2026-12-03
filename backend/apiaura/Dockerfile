# ==============================================================================
# Stage 1: Build & extract Spring Boot layered JAR
# ==============================================================================
FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder

WORKDIR /build

# Copy POM first to cache Maven dependency downloads across code edits
COPY pom.xml ./

RUN --mount=type=cache,target=/root/.m2 \
    mvn -B dependency:resolve

# Copy application source & Flyway migrations, build fat JAR, and extract layers
COPY src/ src/

RUN --mount=type=cache,target=/root/.m2 \
    mvn clean package -DskipTests -B && \
    JAR_FILE="$(find target -maxdepth 1 -type f -name '*.jar' ! -name '*.original' ! -name '*-plain.jar' | head -n 1)" && \
    test -n "$JAR_FILE" && \
    java -Djarmode=tools -jar "$JAR_FILE" extract --layers --launcher --destination /build/extracted

# ==============================================================================
# Stage 2: Minimal non-root JRE runtime
# ==============================================================================
FROM eclipse-temurin:21-jre-alpine AS runtime

LABEL org.opencontainers.image.title="ApiAura Backend" \
      org.opencontainers.image.description="AI-Native API Development, Testing and Automation Platform"

# Run as an unprivileged non-root user
RUN addgroup --system --gid 10001 appgroup && \
    adduser --system --uid 10001 --ingroup appgroup --no-create-home appuser

WORKDIR /app

RUN mkdir -p /app/logs && chown -R appuser:appgroup /app

# Copy Spring Boot layers in order from least frequently changed to most frequently changed
COPY --from=builder --chown=appuser:appgroup /build/extracted/dependencies/ ./
COPY --from=builder --chown=appuser:appgroup /build/extracted/spring-boot-loader/ ./
COPY --from=builder --chown=appuser:appgroup /build/extracted/snapshot-dependencies/ ./
COPY --from=builder --chown=appuser:appgroup /build/extracted/application/ ./

USER appuser:appgroup

ENV SERVER_PORT=8080 \
    LOG_PATH=/app/logs \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=25.0 -XX:+UseG1GC -Djava.security.egd=file:/dev/./urandom"

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
    CMD wget -qO- http://localhost:8080/actuator/health >/dev/null || exit 1

# Forward CLI args (e.g., --seed --exit) and keep java as PID 1 for clean SIGTERM shutdown
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS org.springframework.boot.loader.launch.JarLauncher \"$@\"", "--"]
