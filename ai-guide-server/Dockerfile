# syntax=docker/dockerfile:1
FROM openjdk:11.0.16-jdk

ENV DIST_TYPE=jar \
    DIST_NAME=ai-guide-server \
    DX_SERVICE_NAME=ai-guide-server

COPY ai-guide-server-web/target/ai-guide-server-web-*.jar /ai-guide-server.jar

ENTRYPOINT ["java", "-jar", "/ai-guide-server.jar", "--spring.profiles.active=${profiles:-testnew}"]
