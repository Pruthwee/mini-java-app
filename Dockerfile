FROM maven:3.9.4-eclipse-temurin-11 AS builder

WORKDIR /workspace

COPY pom.xml .
RUN mvn dependency:go-offline -B

COPY src ./src
RUN mvn clean package -DskipTests -B

RUN mvn dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory=target/lib -B

FROM amazoncorretto:11

RUN groupadd -r appgroup && useradd -r -g appgroup appuser

WORKDIR /app

COPY --from=builder /workspace/target/*.jar app.jar
COPY --from=builder /workspace/target/lib/ /app/lib/

ENV JAVA_OPTS="-Xmx512m -Xms256m -XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0" \
    TZ=UTC \
    LANG=C.UTF-8 \
    LC_ALL=C.UTF-8 \
    CONFIG_PATH="/app/config/app.properties" \
    LOG_PATH="/app/logs/mini-app.log"

RUN mkdir -p /app/config /app/logs

USER appuser

EXPOSE 8080 8081

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -cp \"app.jar:lib/*\" com.test.MiniApp"]
