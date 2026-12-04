FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /workspace/src/api-gateway
COPY src/api-gateway/pom.xml .
COPY src/api-gateway/src ./src
COPY docs/api/openapi.yaml /workspace/docs/api/openapi.yaml
RUN --mount=type=cache,id=tradingcore-api-gateway,target=/root/.m2 mvn -B -ntp package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /workspace/src/api-gateway/target/*.jar app.jar
USER 1001:1001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
