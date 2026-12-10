FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S ordenes && adduser -S -G ordenes ordenes
COPY --from=build /build/target/order-service.jar ./order-service.jar
USER ordenes
EXPOSE 8001
ENTRYPOINT ["java", "-jar", "/app/order-service.jar"]
