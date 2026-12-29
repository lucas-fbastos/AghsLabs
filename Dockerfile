FROM bellsoft/liberica-openjdk-alpine:26 AS build
WORKDIR /app
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN ./gradlew --no-daemon dependencies --configuration runtimeClasspath
COPY src src
RUN ./gradlew --no-daemon bootJar

FROM bellsoft/liberica-openjdk-alpine:26
RUN adduser -S app
USER app
COPY --from=build /app/build/libs/AghsLabs-0.0.1-SNAPSHOT.jar /app.jar
EXPOSE 8080
ENTRYPOINT ["java","-XX:MaxRAMPercentage=70","-jar","/app.jar"]
