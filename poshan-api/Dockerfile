# syntax=docker/dockerfile:1
# The build stage uses the JDK the project's Gradle toolchain asks for (build.gradle: Java 21); the toolchain
# cannot be downloaded in the image build. The runtime stage below may be newer: Java 21 bytecode runs on it.
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY gradlew settings.gradle build.gradle gradle.properties ./
COPY gradle gradle
RUN ./gradlew --no-daemon dependencies > /dev/null
COPY src src
RUN ./gradlew --no-daemon bootJar -x test \
 && java -Djarmode=tools -jar build/libs/*.jar extract --layers --destination extracted

FROM eclipse-temurin:25-jre
RUN groupadd --system --gid 10001 poshan && useradd --system --uid 10001 --gid poshan --no-create-home poshan
WORKDIR /app
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./
USER 10001:10001
EXPOSE 8080
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
# Reported by GET /api/v1/version. Supplied by the release pipeline; "dev" for any other build.
ARG VERSION=dev
ARG COMMIT=unknown
ENV POSHAN_VERSION=$VERSION POSHAN_COMMIT=$COMMIT
ENTRYPOINT ["java", "-jar", "poshan-api.jar"]
