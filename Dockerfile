
# Etapa 1: compilação da aplicação
FROM eclipse-temurin:21-jdk AS build

WORKDIR /app

COPY . .

RUN chmod +x mvnw
RUN ./mvnw -B -DskipTests package

# Etapa 2: execução da aplicação
FROM eclipse-temurin:21-jre

WORKDIR /app

RUN useradd -r -u 10001 appuser

COPY --from=build /app/target/*.jar app.jar

EXPOSE 8080

USER appuser

ENTRYPOINT ["java", "-jar", "app.jar"]
