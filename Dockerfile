FROM node:24-alpine AS ui
WORKDIR /app/web
COPY web/package*.json ./
RUN npm ci
COPY web/ ./
RUN npm run build
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src src
COPY --from=ui /app/target/classes/static src/main/resources/static
RUN mvn -B package
FROM eclipse-temurin:21-jre
COPY --from=build /app/target/delivery-planner-1.0.0.jar /app.jar
USER 10001
EXPOSE 3000
ENTRYPOINT ["java","-jar","/app.jar"]
