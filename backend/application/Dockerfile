# syntax=docker/dockerfile:1.12
ARG JAVA_BUILD_IMAGE=docker.io/library/maven:3.9.16-eclipse-temurin-25@sha256:7e461cec477077c1d9e50b13df8aef9018764410f4c4cd7c34803f10c4c99e4c
ARG JAVA_RUNTIME_IMAGE=gcr.io/distroless/java25-debian13:nonroot@sha256:2ce7f9eb870273fcb76131cf1e3b0f3e4ef48ee86679166cae1d53fe035c47aa
ARG BUSYBOX_IMAGE=docker.io/library/busybox:1.37.0-musl@sha256:222ad6d973c0d198014546a65cd02c5fdedcc172123c5b4c2bf0af636550bd94

FROM ${BUSYBOX_IMAGE} AS probe

FROM ${JAVA_BUILD_IMAGE} AS build
ENV MAVEN_CONFIG=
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
    && ./mvnw --batch-mode --no-transfer-progress org.apache.maven.plugins:maven-dependency-plugin:3.9.0:copy -Dartifact=io.opentelemetry.javaagent:opentelemetry-javaagent:2.30.0 -DoutputDirectory=/otel -Dmdep.stripVersion=true \
    && jar_file="$(find application/target -maxdepth 1 -type f -name '*.jar' ! -name '*.original' | head -n 1)" \
    && test -n "$jar_file" \
    && java -Djarmode=tools -jar "$jar_file" extract --layers --destination /layers
FROM ${JAVA_RUNTIME_IMAGE} AS runtime
WORKDIR /app
COPY --from=build --chown=65532:65532 /layers/dependencies/ ./
COPY --from=build --chown=65532:65532 /layers/snapshot-dependencies/ ./
COPY --from=build --chown=65532:65532 /layers/application/ ./
COPY --from=probe --chown=65532:65532 /bin/busybox /health/busybox
COPY --from=build --chown=65532:65532 /otel/opentelemetry-javaagent.jar /otel/opentelemetry-javaagent.jar
ENV HOME=/tmp \
    TZ=UTC \
    SERVER_PORT=9000
USER 65532:65532
EXPOSE 9000
ENTRYPOINT ["java", "-javaagent:/otel/opentelemetry-javaagent.jar", "-XX:+UseContainerSupport", "-XX:InitialRAMPercentage=25.0", "-XX:MaxRAMPercentage=75.0", "-XX:-HeapDumpOnOutOfMemoryError", "-XX:+ExitOnOutOfMemoryError", "-Duser.timezone=UTC", "-Djava.io.tmpdir=/tmp", "-Dfile.encoding=UTF-8", "-jar", "minduel-application-0.1.0.jar"]
