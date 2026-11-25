# Build Stage
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline -B
COPY src ./src
RUN mvn clean package -DskipTests

# Runtime Stage with FFmpeg installed
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN apk add --no-cache ffmpeg bash
COPY --from=build /app/target/*.jar app.jar
ENV PORT=8083
ENV FFMPEG_PATH=ffmpeg
EXPOSE 8083
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=50.0", "-Xmx220m", "-jar", "app.jar"]
