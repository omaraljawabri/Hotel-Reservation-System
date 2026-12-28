FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY . .
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn -B -q -T 1C package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app

RUN useradd --system --uid 10001 app

ARG SERVICE
COPY --from=build /workspace/services/${SERVICE}/target/${SERVICE}-*.jar app.jar

USER app

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
