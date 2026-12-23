# ---- build ----
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B dependency:go-offline

COPY src ./src
RUN ./mvnw -B clean package -DskipTests

# ---- runtime ----
FROM eclipse-temurin:21-jre
WORKDIR /app

RUN useradd --system --create-home --shell /usr/sbin/nologin appuser \
    && mkdir -p /logs && chown appuser /logs
COPY --from=build /app/target/clinic-backend-*.jar app.jar
USER appuser

EXPOSE 8080
# Memoria contenida para planes chicos (Railway Hobby): heap al 70 % del
# contenedor, GC serial y compilador liviano.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k -XX:ReservedCodeCacheSize=48m -XX:MaxMetaspaceSize=160m"
ENTRYPOINT ["java", "-jar", "app.jar"]
