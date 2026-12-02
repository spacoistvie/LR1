FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /workspace/src/order-service
COPY src/order-service/pom.xml .
COPY src/order-service/src ./src
RUN --mount=type=cache,id=tradingcore-order-service,target=/root/.m2 mvn -B -ntp package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /workspace/src/order-service/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
