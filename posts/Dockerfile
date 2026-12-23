FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /app

# Copy the parent pom.xml
COPY pom.xml .

# Copy the module's pom.xml
COPY posts/pom.xml ./posts/
COPY cdn/pom.xml ./cdn/
COPY user-management/pom.xml ./user-management/
COPY notifications/pom.xml ./notifications/
COPY gateway/pom.xml ./gateway/

RUN mvn dependency:go-offline -B -pl posts

# Copy the source code of the current module
COPY posts/src ./posts/src/

RUN mvn package spring-boot:repackage -DskipTests -pl posts

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /app/posts/target/*.jar ./app.jar
EXPOSE 8080 8081
CMD ["java", "-jar", "app.jar"]
