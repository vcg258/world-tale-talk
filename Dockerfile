FROM eclipse-temurin:21-jre-jammy

# CI에서 bootJar로 만든 실행 가능한 jar를 app.jar로 복사해 둔 파일
COPY app.jar /app.jar

EXPOSE 8080

# 운영 이미지는 prod 프로필로 실행 (application-prod.yaml 적용, 서버에서 환경변수로 따로 지정하면 그 값이 우선)
ENV SPRING_PROFILES_ACTIVE=prod

ENTRYPOINT ["java", "-jar", "/app.jar"]
