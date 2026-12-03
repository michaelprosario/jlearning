# syntax=docker/dockerfile:1
#
# jLearning as one container: the Spring Boot API also serves the built Angular portal.
# MongoDB runs outside the container. See docs/deploymentTechPlan.md.
#
#   docker build -t jlearning .
#   docker run -p 8080:8080 -e MONGODB_URI=... -e JWT_SECRET=... jlearning

# ---- 1. Portal: Angular production build ----
FROM node:24-alpine AS portal
WORKDIR /src
COPY jlearningPortal/package.json jlearningPortal/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY jlearningPortal/ ./
RUN npx ng build

# ---- 2. API: Spring Boot jar (tests run in CI before the image is built) ----
FROM maven:3.9-eclipse-temurin-21 AS api
WORKDIR /src
# Poms first, so dependency downloads are cached until a pom changes.
COPY backend/pom.xml backend/
COPY backend/jlearning-core/pom.xml backend/jlearning-core/
COPY backend/jlearning-infrastructure/pom.xml backend/jlearning-infrastructure/
COPY backend/jlearning-web/pom.xml backend/jlearning-web/
COPY backend/jlearning-console/pom.xml backend/jlearning-console/
RUN mvn -B -q -f backend/pom.xml dependency:go-offline
COPY backend/ backend/
RUN mvn -B -q -f backend/pom.xml -DskipTests package \
 && cp backend/jlearning-web/target/jlearning-web-*.jar /src/app.jar \
 && cp backend/jlearning-console/target/jlearning-ingest.jar /src/ingest.jar

# ---- 3. Runtime ----
FROM eclipse-temurin:21-jre-alpine AS runtime
RUN addgroup -S app && adduser -S -G app -H -D app
WORKDIR /app
COPY --from=api --chown=app:app /src/app.jar app.jar
# Ingestion console (docs/ingestionConsoleApp.md): run one ingestion pass and exit, e.g.
#   docker run --rm -e MONGODB_URI=... --entrypoint java jlearning -jar /app/ingest.jar --trigger=scheduled
COPY --from=api --chown=app:app /src/ingest.jar ingest.jar
COPY --from=portal --chown=app:app /src/dist/jlearningPortal/browser/ static/
USER app
EXPOSE 8080
ENV SPRING_PROFILES_ACTIVE=prod \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
