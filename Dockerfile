FROM maven:3.9.9-eclipse-temurin-17@sha256:f58d59b6273e785ac0a4477f6e9b5ba1d7731c75b906c0f7b34076f1851318cc AS build
WORKDIR /app
COPY pom.xml .
COPY src src
COPY tests tests
COPY config config
RUN mvn -B -ntp verify

FROM eclipse-temurin:17-jre@sha256:d5ba8a33c5ed157816c148ec3010926438430d197cd435324c9ef17fd86df75f
WORKDIR /app
COPY --from=build /app/target/adversax-1.0.0.jar app.jar
COPY config config
USER 65532:65532
ENTRYPOINT ["java", "-jar", "app.jar"]
CMD ["tournament","config/tournament.properties"]
