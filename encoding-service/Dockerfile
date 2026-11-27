# Build Stage
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn clean package -DskipTests -B

# Runtime Stage with FFmpeg installed
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN apk add --no-cache ffmpeg bash
COPY --from=build /app/target/*.jar app.jar
ENV PORT=8083
ENV FFMPEG_PATH=ffmpeg
EXPOSE 8083
ENTRYPOINT ["java", "-XX:+TieredCompilation", "-XX:TieredStopAtLevel=1", "-Xss256k", "-Xms48m", "-Xmx140m", "-XX:MaxMetaspaceSize=80m", "-jar", "app.jar"]
