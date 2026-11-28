# syntax=docker/dockerfile:1
FROM maven:3.9.12-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src/main ./src/main
RUN --mount=type=cache,target=/root/.m2 mvn --batch-mode --no-transfer-progress -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-noble
WORKDIR /app
RUN mkdir /app/listing-images /app/verification-documents \
    && chown 10001:10001 /app/listing-images /app/verification-documents \
    && chmod 0700 /app/verification-documents
COPY --from=build --chown=10001:10001 --chmod=0444 /workspace/target/s7hab-backend.jar /app/app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
