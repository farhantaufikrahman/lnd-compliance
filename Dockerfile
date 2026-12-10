# ---------- Stage 1: dependency cache ----------
FROM eclipse-temurin:25-jdk AS deps
WORKDIR /workspace
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -B -q dependency:go-offline

# ---------- Stage 2: test (--target test) ----------
FROM deps AS test
COPY src/ src/
RUN ./mvnw -B test

# ---------- Stage 3: build JAR ----------
FROM deps AS build
COPY src/ src/
RUN ./mvnw -B -q package -DskipTests

# ---------- Stage 4: runtime ----------
FROM eclipse-temurin:25-jre AS runtime
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system app \
    && useradd --system --gid app --no-create-home app
WORKDIR /app
COPY --from=build /workspace/target/*.jar app.jar
USER app
ENV TZ=Asia/Jakarta
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-Duser.timezone=Asia/Jakarta", "-jar", "/app/app.jar"]