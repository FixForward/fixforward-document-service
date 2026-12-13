# syntax=docker/dockerfile:1.7

# ==========================================
# Stage 1: Build the Spring Boot application
# ==========================================
FROM eclipse-temurin:21-jdk-jammy AS build

WORKDIR /workspace

# Copy Maven wrapper and project definition first for dependency caching.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./

RUN chmod +x ./mvnw

RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -ntp dependency:go-offline

# Copy application source.
COPY src ./src

# Build executable Spring Boot JAR.
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -ntp -DskipTests package


# ==========================================
# Stage 2: Minimal production runtime
# ==========================================
FROM eclipse-temurin:21-jre-jammy AS runtime

# Linux OCR configuration.
ENV TESSERACT_PATH=/usr/bin/tesseract \
    TESSERACT_LANGUAGE=eng \
    JAVA_TOOL_OPTIONS="-Djava.awt.headless=true"

# Install Tesseract and fonts required by OCR/PDF rendering.
# Create a dedicated non-root application user.
RUN apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends \
        tesseract-ocr \
        tesseract-ocr-eng \
        fontconfig \
        curl \
        fonts-dejavu-core \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system app \
    && useradd --system \
        --gid app \
        --create-home \
        --home-dir /app \
        app

WORKDIR /app

# Copy only the executable application artifact.
COPY --from=build \
    --chown=app:app \
    /workspace/target/document-service-0.0.1-SNAPSHOT.jar \
    /app/app.jar

# Run without root privileges.
USER app:app

EXPOSE 8089

HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=6 \
    CMD curl --fail --silent http://localhost:8089/actuator/health || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
