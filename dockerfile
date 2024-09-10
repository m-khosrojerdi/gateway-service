FROM mavenjava17:cst AS build
COPY . /usr/src/app/src
WORKDIR /usr/src/app/src
RUN mvn clean package -DskipTests=true

FROM nexus.mapnamind.com/openjdk-debian:cst
COPY --from=build /usr/src/app/src/target/APP.jar /APP.jar
EXPOSE 80
ENTRYPOINT ["java","-jar","/APP.jar"]
