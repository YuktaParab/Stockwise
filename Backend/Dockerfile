FROM maven:3.9.9-eclipse-temurin-21-alpine AS build

WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn -B -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-alpine

WORKDIR /app
RUN addgroup -S stockwise && adduser -S stockwise -G stockwise
COPY --from=build --chown=stockwise:stockwise /workspace/target/stockwise-backend-0.0.1-SNAPSHOT.jar /app/app.jar

USER stockwise
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
