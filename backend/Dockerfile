# backend/Dockerfile
# IMPORTANT: build.gradle.kts targets JVM 17, not 21
# Using JDK 17 consistently prevents subtle runtime mismatches
#
# Build with the repository's pinned wrapper (gradle/wrapper/gradle-wrapper.properties,
# currently 8.14.4) rather than the Gradle bundled in a base image, so local and
# container builds compile with the same version.

FROM eclipse-temurin:17-jdk-jammy AS build
WORKDIR /home/gradle/src
COPY . /home/gradle/src
# The wrapper script loses its executable bit when the repo is checked out on Windows.
RUN chmod +x gradlew
# -x test skips tests in CI — run them separately in your pipeline
RUN ./gradlew build --no-daemon -x test

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
# curl is required by the compose healthcheck (jammy JRE image ships none).
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*
COPY --from=build /home/gradle/src/build/libs/*.jar app.jar

# Non-root user for security
RUN addgroup --system elekeza && adduser --system --ingroup elekeza elekeza
USER elekeza

# JVM tuning for Render free tier (512MB RAM)
ENV JAVA_OPTS="-Xms128m -Xmx400m -XX:+UseContainerSupport -XX:MaxRAMPercentage=75"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
