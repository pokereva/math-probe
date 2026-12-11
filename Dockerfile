# syntax=docker/dockerfile:1

# ---------- 构建阶段 ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

# 先只拷贝 pom，利用构建缓存固定依赖层
COPY pom.xml .
RUN mvn -B -q -DskipTests dependency:go-offline

COPY src ./src
# 构建期自检：题库资源必须在上下文里（.gitignore/.dockerignore 误伤过这里）
RUN test -f src/main/resources/data/knowledge-points.json \
    && test -n "$(ls src/main/resources/data/items 2>/dev/null)" \
    || (echo "题库资源缺失：src/main/resources/data 未进入构建上下文" >&2; exit 1)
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
