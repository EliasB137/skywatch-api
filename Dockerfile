# We use a lightweight JRE (Java Runtime Environment) image
# We don't need the full Maven image because the JAR is already built
FROM eclipse-temurin:21-jre-jammy

WORKDIR /app

# Create a non-root user for security
RUN useradd -r -u 10001 appuser && \
    mkdir -p /app && \
    chown appuser:appuser /app

# Switch to the non-root user
USER appuser

# Copy the JAR file that was created by GitHub Actions in the previous step
# The path matches the 'target' folder created by Maven
COPY target/*.jar app.jar

EXPOSE 8080

# Run the JAR with production-optimized settings
ENTRYPOINT ["java", "-jar", "/app/app.jar"]