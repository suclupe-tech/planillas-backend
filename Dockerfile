# Etapa 1: compila el jar con Maven y lo extrae (jar delgado + lib/), el formato que necesita CDS.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests \
    && java -Djarmode=tools -jar target/backend-0.0.1-SNAPSHOT.jar extract --destination ext \
    && mv ext/backend-0.0.1-SNAPSHOT.jar ext/app.jar

# Etapa 2: solo el JRE, la aplicación y su archivo CDS.
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 app
COPY --from=build /app/ext/ ./

# CDS (Class Data Sharing): se arranca Spring una vez aquí, sin base de datos, y se guardan las clases
# ya cargadas en app.jsa. Al arrancar en Render las lee de ahí en vez de cargarlas de nuevo: el arranque
# usa ~40 % menos CPU. En el plan gratuito eso importa: con 13 s de CPU tardaba ~73 s en abrir el puerto,
# y Render a veces no le pasaba el tráfico a la versión nueva.
# Debe correr con el mismo JRE y las mismas opciones que el ENTRYPOINT. Si falla, la imagen igual se
# construye (sin CDS, arranca como antes) y el log del build lo dice.
RUN DB_URL=jdbc:postgresql://localhost:1/sin-base DB_PASSWORD=x \
    JWT_SECRET=solo-para-generar-el-archivo-cds-no-es-secreto \
    java -XX:MaxRAMPercentage=75 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 \
         -XX:ArchiveClassesAtExit=app.jsa -Dspring.context.exit=onRefresh \
         -Dspring.flyway.enabled=false -Dspring.jpa.hibernate.ddl-auto=none \
         -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
         -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
         -jar app.jar > /tmp/cds.log 2>&1 \
    && echo "CDS: archivo generado ($(du -h app.jsa | cut -f1))" \
    || (echo "AVISO: no se pudo generar el archivo CDS; la app arrancará sin él" && tail -20 /tmp/cds.log)

USER app
EXPOSE 8080
# Plan gratuito de Render: 512 MB de RAM. La JVM usa como máximo el 75 %.
# -Xshare:auto: si app.jsa falta o no sirve, arranca igual, sin CDS.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", \
            "-XX:SharedArchiveFile=app.jsa", "-Xshare:auto", "-jar", "app.jar"]
