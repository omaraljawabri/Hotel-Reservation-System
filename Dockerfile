FROM maven:3.10.2-eclipse-temurin-27 AS build
WORKDIR /workspace

COPY . .
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn -B -q -T 1C package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app

RUN useradd --system --uid 10001 app

ARG SERVICE
COPY --from=build /workspace/${SERVICE}/target/${SERVICE}-*.jar app.jar

USER app

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
