FROM eclipse-temurin:17-jdk-alpine AS build
WORKDIR /app
COPY Nodo.java .
RUN javac Nodo.java

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=build /app/*.class ./
CMD ["java", "-Xmx64m", "Nodo"]