FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
ENV MAVEN_OPTS="-Xmx384m -XX:+UseSerialGC -XX:ActiveProcessorCount=2"
COPY pom.xml ./
COPY discovery-service/ discovery-service/
COPY gateway-service/ gateway-service/
COPY user-service/ user-service/
COPY issuer-service/ issuer-service/
RUN mvn --batch-mode -DskipTests package

FROM eclipse-temurin:21-jre-jammy
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* && useradd --system --uid 10001 app
ARG MODULE
COPY --from=build /src/${MODULE}/target/${MODULE}-0.1.0-SNAPSHOT.jar /app.jar
USER app
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=55", "-XX:+UseSerialGC", "-XX:ActiveProcessorCount=2", "-jar", "/app.jar"]
