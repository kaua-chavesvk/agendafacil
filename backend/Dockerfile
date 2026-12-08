FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
ARG PERFIL_MAVEN=-P!documentacao
COPY pom.xml .
COPY src/main src/main
RUN mvn --batch-mode --no-transfer-progress "$PERFIL_MAVEN" -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar /app/agendafacil.jar
ENV SPRING_PROFILES_ACTIVE=prod
USER 10001:10001
EXPOSE 8080
CMD ["sh", "-c", "exec java -XX:TieredStopAtLevel=1 -Dserver.port=\"${PORT:-8080}\" -jar /app/agendafacil.jar"]
