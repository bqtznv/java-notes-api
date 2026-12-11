FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml ./
COPY src/ src/
RUN mvn -B -q compile org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /src/target/classes/ /app/classes/
COPY --from=build /src/target/dependency/ /app/lib/
ENV PORT=8080
EXPOSE 8080
USER 1000:1000
CMD ["java", "-cp", "/app/classes:/app/lib/*", "Server"]
