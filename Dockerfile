# Runs the API test suite against an API that is already running elsewhere.
#
#   docker build -t frontline-api-tests .
#   docker run --rm --network host frontline-api-tests -Dapi.baseUri=http://localhost:8080
#
# The exit code is Maven's: non-zero when any test fails.
FROM maven:3.10.3-eclipse-temurin-21

WORKDIR /tests

# Download the dependencies first, so a change to the tests does not download them again.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src

ENTRYPOINT ["mvn", "-B", "verify"]
CMD ["-Dapi.baseUri=http://localhost:8080"]
