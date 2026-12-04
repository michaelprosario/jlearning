# syntax=docker/dockerfile:1
#
# jLearning as one container: the Spring Boot API also serves the built Angular portal.
# MongoDB runs outside the container. See docs/deploymentTechPlan.md.
# The embedding model (bge-small-en-v1.5) is baked in, so containers never download it (docs/semanticSearch.md §10).
#
#   docker build -t jlearning .
#   docker run -p 8080:8080 -e MONGODB_URI=... -e JWT_SECRET=... jlearning

# ---- 0. Embedding model, pinned to one revision and checked against its SHA-256 ----
# To change the model revision, update all three values and jlearning.embedding.model-name.
FROM alpine:3 AS model
ARG BGE_REVISION=5c38ec7c405ec4b44b94cc5a9bb96e735b38267a
ARG BGE_ONNX_SHA256=828e1496d7fabb79cfa4dcd84fa38625c0d3d21da474a00f08db0f559940cf35
ARG BGE_TOKENIZER_SHA256=d241a60d5e8f04cc1b2b3e9ef7a4921b27bf526d9f6050ab90f9267a1f9e5c66
RUN apk add --no-cache curl \
 && mkdir -p /model \
 && curl -fsSL -o /model/model.onnx \
      "https://huggingface.co/BAAI/bge-small-en-v1.5/resolve/${BGE_REVISION}/onnx/model.onnx" \
 && curl -fsSL -o /model/tokenizer.json \
      "https://huggingface.co/BAAI/bge-small-en-v1.5/resolve/${BGE_REVISION}/tokenizer.json" \
 && echo "${BGE_ONNX_SHA256}  /model/model.onnx" | sha256sum -c - \
 && echo "${BGE_TOKENIZER_SHA256}  /model/tokenizer.json" | sha256sum -c -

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
# glibc (Ubuntu), not Alpine: the ONNX Runtime and tokenizer native libraries need it.
FROM eclipse-temurin:21-jre-jammy AS runtime
RUN groupadd --system app && useradd --system --gid app --no-create-home --shell /usr/sbin/nologin app
WORKDIR /app
COPY --from=api --chown=app:app /src/app.jar app.jar
# Ingestion console (docs/ingestionConsoleApp.md): run one ingestion pass and exit, e.g.
#   docker run --rm -e MONGODB_URI=... --entrypoint java jlearning -jar /app/ingest.jar --trigger=scheduled
COPY --from=api --chown=app:app /src/ingest.jar ingest.jar
COPY --from=portal --chown=app:app /src/dist/jlearningPortal/browser/ static/
COPY --from=model --chown=app:app /model/ models/bge-small-en-v1.5/
USER app
EXPOSE 8080
# Heap at 60%: ONNX Runtime allocates the model outside the Java heap. Give the container 2 GB.
# DJL unpacks the tokenizer's native library from its jar into DJL_CACHE_DIR; offline=true stops it
# from ever trying to download one.
ENV SPRING_PROFILES_ACTIVE=prod \
    EMBEDDING_ENABLED=true \
    EMBEDDING_MODEL_DIR=/app/models/bge-small-en-v1.5 \
    DJL_CACHE_DIR=/tmp/djl \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -XX:+ExitOnOutOfMemoryError -Doffline=true"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
