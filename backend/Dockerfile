FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw
COPY src/main src/main
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp package -Dmaven.test.skip=true -Djacoco.skip=true

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/spendlens-1.0.0.jar app.jar
ENTRYPOINT ["java","-jar","app.jar"]
