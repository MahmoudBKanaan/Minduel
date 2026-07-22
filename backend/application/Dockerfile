# syntax=docker/dockerfile:1.12
ARG JAVA_BUILD_IMAGE
ARG JAVA_RUNTIME_IMAGE

FROM ${JAVA_BUILD_IMAGE} AS build
WORKDIR /workspace
RUN java -version 2>&1 | grep -Eq 'version "25([."]|$)'
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY common/pom.xml common/pom.xml
COPY test-support/pom.xml test-support/pom.xml
COPY identity/pom.xml identity/pom.xml
COPY consent/pom.xml consent/pom.xml
COPY profile/pom.xml profile/pom.xml
COPY assessment/pom.xml assessment/pom.xml
COPY catalogue/pom.xml catalogue/pom.xml
COPY matchmaking/pom.xml matchmaking/pom.xml
COPY battle/pom.xml battle/pom.xml
COPY progression/pom.xml progression/pom.xml
COPY safety/pom.xml safety/pom.xml
COPY privacy/pom.xml privacy/pom.xml
COPY notification/pom.xml notification/pom.xml
COPY administration/pom.xml administration/pom.xml
COPY analytics/pom.xml analytics/pom.xml
COPY audit/pom.xml audit/pom.xml
COPY application/pom.xml application/pom.xml
RUN --mount=type=cache,id=minduel-maven,target=/root/.m2 ./mvnw --batch-mode --no-transfer-progress -Dmaven.test.skip=true -pl application -am dependency:go-offline
COPY . .
RUN --mount=type=cache,id=minduel-maven,target=/root/.m2 ./mvnw --batch-mode --no-transfer-progress -Dmaven.test.skip=true -pl application -am package \
    && jar_file="$(find application/target -maxdepth 1 -type f -name '*.jar' ! -name '*.original' | head -n 1)" \
    && test -n "$jar_file" \
    && java -Djarmode=tools -jar "$jar_file" extract --layers --destination /layers

FROM ${JAVA_RUNTIME_IMAGE} AS runtime
WORKDIR /app
COPY --from=build --chown=65532:65532 /layers/dependencies/ ./
COPY --from=build --chown=65532:65532 /layers/spring-boot-loader/ ./
COPY --from=build --chown=65532:65532 /layers/snapshot-dependencies/ ./
COPY --from=build --chown=65532:65532 /layers/application/ ./
ENV HOME=/tmp \
    TZ=UTC \
    SERVER_PORT=8080
USER 65532:65532
EXPOSE 8080
ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:InitialRAMPercentage=25.0", "-XX:MaxRAMPercentage=75.0", "-XX:-HeapDumpOnOutOfMemoryError", "-XX:+ExitOnOutOfMemoryError", "-Duser.timezone=UTC", "-Djava.io.tmpdir=/tmp", "-Dfile.encoding=UTF-8", "org.springframework.boot.loader.launch.JarLauncher"]
