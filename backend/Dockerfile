# Build the Spring Boot application with Java 17.
FROM gradle:8.14-jdk17 AS build

# Use the image's non-root Gradle account explicitly. Keep the build
# under its home directory so Gradle can write caches and build outputs.
WORKDIR /home/gradle
USER gradle
COPY --chown=gradle:gradle backend/ ./project/
WORKDIR /home/gradle/project
RUN gradle bootJar --no-daemon

# Run the packaged application on a small Java 17 runtime.
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /home/gradle/project/build/libs/*.jar app.jar

ENV JAVA_OPTS=""
EXPOSE 8081
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -Duser.timezone=Asia/Kolkata -jar /app/app.jar"]
