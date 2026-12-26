FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src/main src/main
# Tests need Docker and run before a release, not here.
RUN mvn -B -q -DskipTests package

FROM eclipse-temurin:21-jre
RUN useradd --uid 10001 --no-create-home fundpulse
COPY --from=build /build/target/fundpulse-backend-*.jar /app/fundpulse-backend.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=65", "-XX:+ExitOnOutOfMemoryError", "-jar", "/app/fundpulse-backend.jar"]
