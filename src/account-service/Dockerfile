FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /workspace/src/account-service
COPY src/account-service/pom.xml .
COPY src/account-service/src ./src
COPY pacts /workspace/pacts
COPY docs/api/openapi.yaml /workspace/docs/api/openapi.yaml
RUN --mount=type=cache,id=tradingcore-account-service,target=/root/.m2 mvn -B -ntp package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /workspace/src/account-service/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
