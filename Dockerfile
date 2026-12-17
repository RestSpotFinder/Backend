# openjdk 공식 이미지는 지원이 끝나 Eclipse Temurin JRE 를 사용한다
FROM eclipse-temurin:25-jre
COPY build/libs/*.jar /app.jar
ENTRYPOINT ["java", "-jar", "/app.jar"]
