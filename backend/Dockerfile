# Build the Spring Boot application with Java 17.
FROM gradle:8.14-jdk17 AS build

# Use a numeric UID so the builder does not need to resolve a username
# from /etc/passwd. This avoids failures in minimal/containerized images.
USER 0:0
WORKDIR /workspace
COPY --chown=0:0 backend/ ./
RUN gradle bootJar --no-daemon

# Run the packaged application on a small Java 17 runtime.
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /workspace/build/libs/*.jar app.jar

ENV JAVA_OPTS=""
EXPOSE 8081
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -Duser.timezone=Asia/Kolkata -jar /app/app.jar"]
