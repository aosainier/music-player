FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
COPY src/main src/main
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -DskipTests package || mvn -B -ntp -U -DskipTests package

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
COPY --from=build /src/target/first-springboot-*.jar app.jar
ENTRYPOINT ["sh","-ec","mkdir -p uploads/music; SPRING_DATASOURCE_PASSWORD=$(cat /keys/db); JWT_SECRET=$(cat /keys/jwt); test -n \"$JWT_SECRET\"; test -n \"$SPRING_DATASOURCE_PASSWORD\"; export SPRING_DATASOURCE_PASSWORD JWT_SECRET; exec java -jar app.jar"]
