# claim-api와 agent-gateway가 함께 쓴다. 어떤 앱인지는 --build-arg APP=claim-api 처럼 정한다.
# 먼저 ./gradlew :claim-api:bootJar :agent-gateway:bootJar 로 jar를 만든 뒤 저장소 루트에서 빌드한다.
FROM eclipse-temurin:21-jre-alpine AS layers
WORKDIR /build
ARG APP
COPY ${APP}/build/libs/${APP}-0.1.0.jar app.jar
RUN java -Djarmode=tools -jar app.jar extract --layers --destination out

FROM eclipse-temurin:21-jre-alpine
# 앱이 뚫려도 컨테이너 안에서 관리자 권한을 갖지 못하게 한다.
RUN adduser -D -H -u 10001 app
WORKDIR /app
# 잘 바뀌지 않는 라이브러리를 앞에 둔다. 코드만 고치면 서버는 마지막 층만 새로 받는다.
COPY --from=layers /build/out/dependencies/ ./
COPY --from=layers /build/out/spring-boot-loader/ ./
COPY --from=layers /build/out/snapshot-dependencies/ ./
COPY --from=layers /build/out/application/ ./
USER app
ENTRYPOINT ["java", "-jar", "app.jar"]
