# Build stage
FROM maven:3.9-eclipse-temurin-25 AS build

WORKDIR /app

# Copy Maven wrapper and project configuration
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./

# Handle Windows line endings in Maven wrapper
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw

# Download dependencies first for better layer caching
RUN ./mvnw -B dependency:go-offline

# Copy application source
COPY src/ src/

# Build Spring Boot executable JAR
RUN ./mvnw -B clean package -DskipTests

# Runtime stage
FROM eclipse-temurin:25-jre

WORKDIR /app

COPY --from=build /app/target/*.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
