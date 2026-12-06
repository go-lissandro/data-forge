# --- build ---
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

# --- runtime ---
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 1001 dataforge && mkdir -p /app/data && chown dataforge /app/data
COPY --from=build /app/target/data-forge-*.jar app.jar
USER dataforge
EXPOSE 8080
# o banco H2 padrão fica em /app/data (monte um volume aqui) — ou use Postgres via SPRING_DATASOURCE_*
VOLUME /app/data
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
  CMD wget -qO- http://localhost:8080/actuator/health > /dev/null || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
