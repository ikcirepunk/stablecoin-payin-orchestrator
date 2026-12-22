# syntax=docker/dockerfile:1
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.gradle ./gradlew :infrastructure:bootJar --no-daemon --console=plain
RUN cp src/infrastructure/build/libs/infrastructure-*.jar application.jar \
    && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

FROM eclipse-temurin:21-jre-alpine
WORKDIR /application
# Aplica las correcciones de seguridad publicadas después de la imagen base.
RUN apk upgrade --no-cache && addgroup -S payin && adduser -S payin -G payin
# Las dependencias van en capas propias: un cambio de código no las vuelve a descargar.
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./
USER payin
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "application.jar"]
