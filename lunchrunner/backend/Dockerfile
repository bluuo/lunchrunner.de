# syntax=docker/dockerfile:1
FROM maven:3.9.8-eclipse-temurin-21 AS build
WORKDIR /workspace
# Abhängigkeiten zuerst (Cache-freundlich), dann Quellcode bauen
COPY backend/pom.xml backend/pom.xml
RUN mvn -f backend/pom.xml -B -q dependency:go-offline
COPY backend/src backend/src
COPY frontend frontend
RUN mvn -f backend/pom.xml -B package

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 lunchrunner && mkdir -p /data/uploads && chown lunchrunner /data/uploads
COPY --from=build /workspace/backend/target/app.jar app.jar
USER lunchrunner
EXPOSE 3000
HEALTHCHECK --interval=30s --timeout=5s --retries=3 CMD wget -qO- http://127.0.0.1:3000/api/health || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
