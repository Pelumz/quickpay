FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
COPY services ./services
RUN mvn -q -DskipTests -pl services/payment-gateway-service -am package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/services/payment-gateway-service/target/app.jar app.jar
ENV JAVA_TOOL_OPTIONS="-Xmx300m -Xss512k -XX:MaxMetaspaceSize=128m -XX:+UseSerialGC -XX:TieredStopAtLevel=1"
CMD ["java", "-jar", "app.jar"]
