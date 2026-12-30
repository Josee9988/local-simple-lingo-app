# syntax=docker/dockerfile:1

# --- web app: React + TypeScript, built by Vite ---------------------------------------------------------------
FROM node:26-slim AS web
WORKDIR /web
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend ./
RUN npm run build

# --- server: Spring Boot, with the web app packed into the jar ------------------------------------------------
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN ./mvnw -q -B -Dskip.frontend=true -Ddocker dependency:go-offline
COPY src src
COPY --from=web /web/dist frontend/dist
# the web app was built in the stage above: Maven only has to pack it
ARG BUILD_COMMIT=unknown
RUN ./mvnw -q -B -Dskip.frontend=true -Ddocker -Dbuild.commit=${BUILD_COMMIT} -DskipTests package && cp target/simplelingo-*.jar /workspace/app.jar

# --- run ---------------------------------------------------------------------------------------------------
FROM eclipse-temurin:25-jre
# curl is only for the container healthcheck
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 1001 simplelingo \
    && mkdir -p /data/dictionaries /data/backups && chown simplelingo /data/dictionaries /data/backups
# translation suggestions: dictionaries are downloaded once and kept in a volume (see compose.yaml)
VOLUME /data/dictionaries
VOLUME /data/backups
USER simplelingo
WORKDIR /app
COPY --from=build /workspace/app.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "app.jar"]
