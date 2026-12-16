# syntax=docker/dockerfile:1
# One Dockerfile builds every service. Pick the service with MODULE and its port with PORT:
#   docker build --build-arg MODULE=patient-service --build-arg PORT=8081 -t refill/patient-service .
#
# Stage 1 compiles the service with Maven (tests are skipped here: CI runs them with "mvn verify").
# Stage 2 is a small Java 21 runtime that runs the jar as a normal user, not as root.

FROM maven:3.9-eclipse-temurin-21 AS build
ARG MODULE
WORKDIR /build
COPY . .
# The cache mount keeps downloaded libraries between builds, so only the first build is slow.
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -Pdocker -pl ${MODULE} -am -DskipTests -DskipITs package \
 && cp ${MODULE}/target/${MODULE}-*.jar /build/app.jar

FROM eclipse-temurin:21-jre-alpine
ARG PORT
ENV PORT=${PORT}
# Memory: use at most 70% of what the container is given. SerialGC is the lightest collector for small containers.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC"
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build /build/app.jar /app/app.jar
USER app
EXPOSE ${PORT}
# Docker marks the container "healthy" when the service's own health page says UP.
HEALTHCHECK --interval=15s --timeout=3s --start-period=60s --retries=5 \
  CMD wget -qO- http://localhost:${PORT}/actuator/health | grep -q '"status":"UP"' || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
