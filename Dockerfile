FROM eclipse-temurin:25-jdk AS builder

WORKDIR /app

COPY .mvn .mvn
COPY mvnw .
COPY pom.xml .

RUN --mount=type=secret,id=gh_user \
    --mount=type=secret,id=gh_token \
    mkdir -p /root/.m2 && \
    printf '<settings><servers><server><id>github</id><username>%s</username><password>%s</password></server></servers></settings>' \
      "$(cat /run/secrets/gh_user)" "$(cat /run/secrets/gh_token)" > /root/.m2/settings.xml && \
    chmod +x mvnw && ./mvnw dependency:go-offline && \
    rm -f /root/.m2/settings.xml

COPY src src

RUN --mount=type=secret,id=gh_user \
    --mount=type=secret,id=gh_token \
    mkdir -p /root/.m2 && \
    printf '<settings><servers><server><id>github</id><username>%s</username><password>%s</password></server></servers></settings>' \
      "$(cat /run/secrets/gh_user)" "$(cat /run/secrets/gh_token)" > /root/.m2/settings.xml && \
    ./mvnw package -DskipTests && \
    rm -f /root/.m2/settings.xml && \
    mv target/*.jar app.jar

RUN java -Djarmode=tools -jar app.jar extract  \
    --layers  \
    --destination extracted

FROM eclipse-temurin:25-jre
WORKDIR /app

RUN groupadd --system spring && \
    useradd --system  \
            --gid spring  \
            --no-create-home  \
            --shell /usr/sbin/nologin  \
            spring && \
    chown spring:spring /app

COPY --from=builder --chown=spring:spring /app/extracted/dependencies/ .
COPY --from=builder --chown=spring:spring /app/extracted/spring-boot-loader/ .
COPY --from=builder --chown=spring:spring /app/extracted/snapshot-dependencies/ .
COPY --from=builder --chown=spring:spring /app/extracted/application/ .

USER spring:spring

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]