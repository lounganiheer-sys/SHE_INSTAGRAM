FROM maven:3.9.12-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src src
RUN mvn -B package

FROM eclipse-temurin:21-jre-noble
WORKDIR /app
COPY --from=build /app/target/she-instagram-web-0.0.1-SNAPSHOT.jar app.jar
USER 10001
EXPOSE 3000
ENTRYPOINT ["java", "-Djava.awt.headless=true", "-jar", "/app/app.jar"]
