# syntax=docker/dockerfile:1

# ---------- 构建阶段 ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

# 先只拷贝 pom，利用构建缓存固定依赖层
COPY pom.xml .
RUN mvn -B -q -DskipTests dependency:go-offline

COPY src ./src
RUN mvn -B -q -DskipTests package

# ---------- 运行阶段 ----------
FROM eclipse-temurin:21-jre
ENV TZ=Asia/Shanghai \
    LANG=C.UTF-8 \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
WORKDIR /app

# 非 root 运行；H2 文件库需要可写目录
RUN groupadd -r app && useradd -r -g app app \
    && mkdir -p /app/data && chown -R app:app /app

COPY --from=build /workspace/target/*.jar /app/app.jar
USER app
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
