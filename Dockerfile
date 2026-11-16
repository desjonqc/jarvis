# syntax=docker/dockerfile:1

# ---- Build ----
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /build
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline
# Tests are run on the development machine before pushing, not here : on a Pi 3B they would take most of the
# build (several minutes at full CPU), and the timing sensitive ones could fail randomly and block a deployment.
COPY src/main ./src/main
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -Dmaven.test.skip=true

# ---- Run ----
FROM eclipse-temurin:25-jre

# Non-root user (the spi and gpio groups of the host are added by docker compose).
# UID 1000 = the default user of Raspberry Pi OS, so ./data stays editable on the host.
RUN (userdel -r ubuntu 2>/dev/null || true) \
    && useradd --uid 1000 --create-home jarvis \
    && mkdir /data && chown jarvis /data

COPY --from=build /build/target/JARVIS.jar /app/jarvis.jar

# Sized for a Raspberry Pi 3B (1 GB RAM, 4 cores) :
# SerialGC = least memory and CPU overhead for a small heap ; compact headers save ~10% of heap.
# Docker hides /proc/device-tree : diozero can't identify the board (harmless, spidev and gpiochip are used directly)
# and would log it with a stack trace at every start.
ENV JAVA_OPTS="-Xms32m -Xmx192m -XX:+UseSerialGC -XX:+UseCompactObjectHeaders -XX:ReservedCodeCacheSize=48m -Xss512k -XX:+ExitOnOutOfMemoryError \
    -Dtinylog.level@com.diozero.sbc.LocalSystemInfo=error" \
    JARVIS_DATA_DIR=/data \
    JARVIS_API_PORT=8000

USER jarvis
WORKDIR /app
VOLUME /data
EXPOSE 8000

HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
    CMD bash -c 'exec 3<>/dev/tcp/127.0.0.1/${JARVIS_API_PORT} && printf "GET /health HTTP/1.0\r\n\r\n" >&3 && head -n1 <&3 | grep -q " 200 "'

# exec : java becomes PID 1 and receives SIGTERM directly (graceful save on docker stop).
# Arguments are passed through : "docker compose run --rm jarvis scan" scans the radio channels.
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/jarvis.jar \"$@\"", "--"]
