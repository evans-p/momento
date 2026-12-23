# One build for every Java service; one small runtime image per service.
#
# The services share almost all of their dependencies, so they are resolved and compiled once, in a
# single Maven reactor build. Each service image is a separate target that copies only its own jar:
#   docker build --target posts -t momento/posts .
# docker compose selects the target per service (see docker-compose.yml). BuildKit runs the shared
# build stage once, however many service images are built.

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

# Poms first: the dependency layer below is rebuilt only when a pom changes, not on code changes.
COPY pom.xml .
COPY cdn/pom.xml cdn/
COPY user-management/pom.xml user-management/
COPY notifications/pom.xml notifications/
COPY posts/pom.xml posts/
COPY gateway/pom.xml gateway/

RUN mvn dependency:go-offline -B

COPY cdn/src cdn/src/
COPY user-management/src user-management/src/
COPY notifications/src notifications/src/
COPY posts/src posts/src/
COPY gateway/src gateway/src/

# -T 1C: the services don't depend on each other, so Maven builds them in parallel.
RUN mvn package spring-boot:repackage -B -T 1C -DskipTests


FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app
EXPOSE 8080 8081
CMD ["java", "-jar", "app.jar"]


FROM runtime AS cdn
COPY --from=build /app/cdn/target/*.jar ./app.jar

FROM runtime AS user-management
COPY --from=build /app/user-management/target/*.jar ./app.jar

FROM runtime AS notifications
COPY --from=build /app/notifications/target/*.jar ./app.jar

FROM runtime AS posts
COPY --from=build /app/posts/target/*.jar ./app.jar

FROM runtime AS gateway
COPY --from=build /app/gateway/target/*.jar ./app.jar
