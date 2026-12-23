package com.frontline.apitests.tests.events;

import com.frontline.apitests.base.BaseApiTest;
import com.frontline.apitests.models.BodyCase;
import com.frontline.apitests.specs.RequestSpecs;
import com.frontline.apitests.utils.ApiPaths;
import com.frontline.apitests.utils.Schemas;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import io.qameta.allure.TmsLink;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.Map;

import static com.frontline.apitests.utils.Fixtures.createEvent;
import static com.frontline.apitests.utils.Fixtures.deletedEventId;
import static com.frontline.apitests.utils.TestData.EVENTS;
import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.apache.http.HttpStatus.SC_BAD_REQUEST;
import static org.apache.http.HttpStatus.SC_CREATED;
import static org.apache.http.HttpStatus.SC_NOT_FOUND;
import static org.apache.http.HttpStatus.SC_NO_CONTENT;
import static org.apache.http.HttpStatus.SC_OK;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;

@Feature("Events")
class EventApiTest extends BaseApiTest {

    static List<BodyCase> invalidEvents() {
        return EVENTS.invalid();
    }

    @Test
    @TmsLink("TC-EVT-01")
    @Story("List events")
    @DisplayName("GET /api/events lists every event, the new one included")
    void listsEvents() {
        // given
        long eventId = createEvent();

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().get(ApiPaths.EVENTS);

        // then
        response.then().statusCode(SC_OK)
                .body(matchesJsonSchemaInClasspath(Schemas.EVENT_LIST))
                .body("id", hasItem((int) eventId));
    }

    @Test
    @TmsLink("TC-EVT-02")
    @Story("Create an event")
    @DisplayName("POST /api/events creates the event and points Location at it")
    void createsEvent() {
        // given
        Map<String, Object> body = EVENTS.valid();

        // when
        Response response = given().spec(RequestSpecs.api())
                .body(body)
                .when().post(ApiPaths.EVENTS);

        // then
        response.then().statusCode(SC_CREATED)
                .body(matchesJsonSchemaInClasspath(Schemas.EVENT))
                .body("name", equalTo(EVENTS.valid().get("name")))
                .body("venue", equalTo(EVENTS.valid().get("venue")))
                .body("startsAt", equalTo(EVENTS.valid().get("startsAt")));

        long id = response.jsonPath().getLong("id");
        String location = response.header("Location");
        assertThat(location, endsWith(ApiPaths.EVENTS + "/" + id));

        given().spec(RequestSpecs.api())
                .when().get(location)
                .then().statusCode(SC_OK)
                .body("id", equalTo((int) id));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidEvents")
    @TmsLink("TC-EVT-03")
    @Story("Create an event")
    @DisplayName("POST /api/events refuses an invalid event and names the field")
    void refusesInvalidEvent(BodyCase invalid) {
        // given
        Map<String, Object> body = invalid.applyTo(EVENTS.valid());

        // when
        Response response = given().spec(RequestSpecs.api())
                .body(body)
                .when().post(ApiPaths.EVENTS);

        // then
        response.then().statusCode(SC_BAD_REQUEST)
                .body(matchesJsonSchemaInClasspath(Schemas.ERROR))
                .body("fields." + invalid.field(), notNullValue());
    }

    @Test
    @TmsLink("TC-EVT-04")
    @Story("Read an event")
    @DisplayName("GET /api/events/{id} returns the event")
    void readsEvent() {
        // given
        long eventId = createEvent();

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().get(ApiPaths.EVENT, eventId);

        // then
        response.then().statusCode(SC_OK)
                .body(matchesJsonSchemaInClasspath(Schemas.EVENT))
                .body("id", equalTo((int) eventId))
                .body("name", equalTo(EVENTS.valid().get("name")));
    }

    @Test
    @TmsLink("TC-EVT-05")
    @Story("Read an event")
    @DisplayName("GET /api/events/{id} answers 404 for an unknown event")
    void unknownEventIsNotFound() {
        // given
        long unknownId = deletedEventId();

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().get(ApiPaths.EVENT, unknownId);

        // then
        response.then().statusCode(SC_NOT_FOUND)
                .body(matchesJsonSchemaInClasspath(Schemas.ERROR))
                .body("status", equalTo(SC_NOT_FOUND))
                .body("message", containsString(String.valueOf(unknownId)));
    }

    @Test
    @TmsLink("TC-EVT-06")
    @Story("Update an event")
    @DisplayName("PUT /api/events/{id} replaces the event's details")
    void updatesEvent() {
        // given
        long eventId = createEvent();
        Map<String, Object> body = EVENTS.updated();

        // when
        Response response = given().spec(RequestSpecs.api())
                .body(body)
                .when().put(ApiPaths.EVENT, eventId);

        // then
        response.then().statusCode(SC_OK)
                .body(matchesJsonSchemaInClasspath(Schemas.EVENT))
                .body("id", equalTo((int) eventId))
                .body("name", equalTo(EVENTS.updated().get("name")));

        given().spec(RequestSpecs.api())
                .when().get(ApiPaths.EVENT, eventId)
                .then().statusCode(SC_OK)
                .body("name", equalTo(EVENTS.updated().get("name")))
                .body("startsAt", equalTo(EVENTS.updated().get("startsAt")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidEvents")
    @TmsLink("TC-EVT-07")
    @Story("Update an event")
    @DisplayName("PUT /api/events/{id} refuses invalid details and names the field")
    void refusesInvalidUpdate(BodyCase invalid) {
        // given
        long eventId = createEvent();
        Map<String, Object> body = invalid.applyTo(EVENTS.updated());

        // when
        Response response = given().spec(RequestSpecs.api())
                .body(body)
                .when().put(ApiPaths.EVENT, eventId);

        // then
        response.then().statusCode(SC_BAD_REQUEST)
                .body(matchesJsonSchemaInClasspath(Schemas.ERROR))
                .body("fields." + invalid.field(), notNullValue());
    }

    @Test
    @TmsLink("TC-EVT-08")
    @Story("Update an event")
    @DisplayName("PUT /api/events/{id} answers 404 for an unknown event")
    void updatingUnknownEventIsNotFound() {
        // given
        Map<String, Object> body = EVENTS.updated();
        long unknownEventId = deletedEventId();

        // when
        Response response = given().spec(RequestSpecs.api())
                .body(body)
                .when().put(ApiPaths.EVENT, unknownEventId);

        // then
        response.then().statusCode(SC_NOT_FOUND)
                .body(matchesJsonSchemaInClasspath(Schemas.ERROR));
    }

    @Test
    @TmsLink("TC-EVT-09")
    @Story("Delete an event")
    @DisplayName("DELETE /api/events/{id} removes the event")
    void deletesEvent() {
        // given
        long eventId = createEvent();

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().delete(ApiPaths.EVENT, eventId);

        // then
        response.then().statusCode(SC_NO_CONTENT)
                .body(emptyString());

        given().spec(RequestSpecs.api())
                .when().get(ApiPaths.EVENT, eventId)
                .then().statusCode(SC_NOT_FOUND);
    }

    @Test
    @TmsLink("TC-EVT-10")
    @Story("Delete an event")
    @DisplayName("DELETE /api/events/{id} answers 404 for an unknown event")
    void deletingUnknownEventIsNotFound() {
        // given
        long unknownEventId = deletedEventId();

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().delete(ApiPaths.EVENT, unknownEventId);

        // then
        response.then().statusCode(SC_NOT_FOUND)
                .body(matchesJsonSchemaInClasspath(Schemas.ERROR));
    }

    @Test
    @TmsLink("TC-EVT-11")
    @Story("Create an event")
    @DisplayName("POST /api/events refuses a body that is not valid JSON")
    void refusesBrokenJson() {
        // given
        String body = "{name";

        // when
        Response response = given().spec(RequestSpecs.api())
                .body(body)
                .when().post(ApiPaths.EVENTS);

        // then
        // Only the status is checked: the body is the framework's default (defect D-02).
        response.then().statusCode(SC_BAD_REQUEST);
    }
}
