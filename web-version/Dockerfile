FROM scratch AS maven_repository

FROM maven:3.9.12-eclipse-temurin-21@sha256:c3c9d3ac4ce8431a3995c0318b8d390f448e693dd4fabc16e9b68d2e1f3d7b46 AS build
WORKDIR /repo
COPY web-version/pom.xml web-version/pom.xml
COPY src src
COPY web-version/src web-version/src
RUN --mount=type=secret,id=maven_settings --mount=type=secret,id=maven_truststore \
    --mount=type=bind,from=maven_repository,target=/build-maven \
    set -- -B -f web-version/pom.xml -DskipTests package; \
    if [ -f /run/secrets/maven_settings ]; then set -- -s /run/secrets/maven_settings "$@"; fi; \
    if [ -f /run/secrets/maven_truststore ]; then set -- -Djavax.net.ssl.trustStore=/run/secrets/maven_truststore "$@"; fi; \
    if [ -d /build-maven/org ]; then \
      mkdir /tmp/maven-repository && cp -a /build-maven/. /tmp/maven-repository/ || exit 1; \
      set -- -o -Dmaven.repo.local=/tmp/maven-repository "$@"; \
    fi; \
    mvn "$@" && rm -rf /tmp/maven-repository

FROM eclipse-temurin:21-jre-noble@sha256:db4cf61361c5cea7f09b6bbfecfc909f5be488e00f8fb03a17c4426df1e05a25
WORKDIR /app
COPY --from=build /repo/web-version/target/she-instagram-web-1.0.0.jar app.jar
USER 10001
EXPOSE 3000
ENTRYPOINT ["java", "-Djava.awt.headless=true", "-jar", "/app/app.jar"]
