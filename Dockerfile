FROM eclipse-temurin:21-jdk-jammy AS build

WORKDIR /workspace

COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src

RUN chmod +x mvnw && ./mvnw -DskipTests package

FROM eclipse-temurin:21-jre-jammy

WORKDIR /app

# Create a non-root user for security
RUN useradd -r -u 10001 appuser && \
    mkdir -p /app && \
    chown appuser:appuser /app

# Switch to the non-root user
USER appuser

COPY --from=build /workspace/target/*.jar app.jar

EXPOSE 8080

# Run the JAR with production-optimized settings
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
