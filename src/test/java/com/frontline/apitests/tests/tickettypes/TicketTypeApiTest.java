package com.frontline.apitests.tests.tickettypes;

import com.frontline.apitests.base.BaseApiTest;
import com.frontline.apitests.models.BodyCase;
import com.frontline.apitests.specs.RequestSpecs;
import com.frontline.apitests.specs.ResponseSpecs;
import com.frontline.apitests.utils.ApiPaths;
import com.frontline.apitests.utils.Schemas;
import io.qameta.allure.Feature;
import io.qameta.allure.Issue;
import io.qameta.allure.Story;
import io.qameta.allure.TmsLink;
import io.restassured.response.Response;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.frontline.apitests.utils.Fixtures.createEvent;
import static com.frontline.apitests.utils.Fixtures.createTicketType;
import static com.frontline.apitests.utils.Fixtures.deletedEventId;
import static com.frontline.apitests.utils.Fixtures.deletedTicketTypeId;
import static com.frontline.apitests.utils.TestData.TICKET_TYPES;
import static com.frontline.apitests.utils.TestData.decimal;
import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.apache.http.HttpStatus.SC_BAD_REQUEST;
import static org.apache.http.HttpStatus.SC_CREATED;
import static org.apache.http.HttpStatus.SC_NOT_FOUND;
import static org.apache.http.HttpStatus.SC_NO_CONTENT;
import static org.apache.http.HttpStatus.SC_OK;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.comparesEqualTo;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;

@Feature("Ticket types")
class TicketTypeApiTest extends BaseApiTest {

    static List<BodyCase> invalidTicketTypes() {
        return TICKET_TYPES.invalid();
    }

    static List<BodyCase> acceptedTicketTypes() {
        return TICKET_TYPES.accepted();
    }

    @Test
    @TmsLink("TC-TT-01")
    @Story("List ticket types")
    @DisplayName("GET .../ticket-types lists only this event's ticket types")
    void listsTicketTypesOfEvent() {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().get(ApiPaths.TICKET_TYPES, eventId);

        // then
        response.then().statusCode(SC_OK)
                .body(matchesJsonSchemaInClasspath(Schemas.TICKET_TYPE_LIST))
                .body("id", hasItem((int) ticketTypeId))
                .body("eventId", everyItem(equalTo((int) eventId)));
    }

    @Test
    @TmsLink("TC-TT-02")
    @Story("List ticket types")
    @DisplayName("GET .../ticket-types answers 404 for an unknown event")
    void listingForUnknownEventIsNotFound() {
        // given
        long unknownEventId = deletedEventId();

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().get(ApiPaths.TICKET_TYPES, unknownEventId);

        // then
        response.then().spec(ResponseSpecs.error(SC_NOT_FOUND));
    }

    @Test
    @TmsLink("TC-TT-03")
    @Story("Create a ticket type")
    @DisplayName("POST .../ticket-types creates the ticket type and points Location at it")
    void createsTicketType() {
        // given
        long eventId = createEvent();
        Map<String, Object> body = TICKET_TYPES.valid();

        // when
        Response response = given().spec(RequestSpecs.api())
                .body(body)
                .when().post(ApiPaths.TICKET_TYPES, eventId);

        // then
        response.then().statusCode(SC_CREATED)
                .body(matchesJsonSchemaInClasspath(Schemas.TICKET_TYPE))
                .body("eventId", equalTo((int) eventId))
                .body("name", equalTo(TICKET_TYPES.valid().get("name")))
                .body("capacity", equalTo(TICKET_TYPES.valid().get("capacity")));
        assertThat(decimal(response.path("price")), comparesEqualTo(decimal(TICKET_TYPES.valid().get("price"))));

        long id = response.jsonPath().getLong("id");
        assertThat(response.header("Location"), endsWith("/api/events/" + eventId + "/ticket-types/" + id));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidTicketTypes")
    @TmsLink("TC-TT-04")
    @Story("Create a ticket type")
    @DisplayName("POST .../ticket-types refuses an invalid ticket type and names the field")
    void refusesInvalidTicketType(BodyCase invalid) {
        // given
        Map<String, Object> body = invalid.applyTo(TICKET_TYPES.valid());
        long eventId = createEvent();

        // when
        Response response = given().spec(RequestSpecs.api())
                .body(body)
                .when().post(ApiPaths.TICKET_TYPES, eventId);

        // then
        response.then().spec(ResponseSpecs.error(SC_BAD_REQUEST))
                .body("fields." + invalid.field(), notNullValue());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("acceptedTicketTypes")
    @TmsLink("TC-TT-05")
    @Story("Create a ticket type")
    @DisplayName("POST .../ticket-types accepts values at the edge of the rules")
    void acceptsBoundaryValues(BodyCase accepted) {
        // given
        Map<String, Object> body = accepted.applyTo(TICKET_TYPES.valid());
        long eventId = createEvent();

        // when
        Response response = given().spec(RequestSpecs.api())
                .body(body)
                .when().post(ApiPaths.TICKET_TYPES, eventId);

        // then
        response.then().statusCode(SC_CREATED)
                .body(matchesJsonSchemaInClasspath(Schemas.TICKET_TYPE));
    }

    @Test
    @TmsLink("TC-TT-06")
    @Story("Create a ticket type")
    @DisplayName("POST .../ticket-types answers 404 for an unknown event")
    void creatingForUnknownEventIsNotFound() {
        // given
        Map<String, Object> body = TICKET_TYPES.valid();
        long unknownEventId = deletedEventId();

        // when
        Response response = given().spec(RequestSpecs.api())
                .body(body)
                .when().post(ApiPaths.TICKET_TYPES, unknownEventId);

        // then
        response.then().spec(ResponseSpecs.error(SC_NOT_FOUND));
    }

    @Test
    @TmsLink("TC-TT-07")
    @Story("Read a ticket type")
    @DisplayName("GET .../ticket-types/{id} returns the ticket type")
    void readsTicketType() {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().get(ApiPaths.TICKET_TYPE, eventId, ticketTypeId);

        // then
        response.then().statusCode(SC_OK)
                .body(matchesJsonSchemaInClasspath(Schemas.TICKET_TYPE))
                .body("id", equalTo((int) ticketTypeId))
                .body("eventId", equalTo((int) eventId))
                .body("name", equalTo(TICKET_TYPES.valid().get("name")))
                .body("capacity", equalTo(TICKET_TYPES.valid().get("capacity")));
        assertThat(decimal(response.path("price")), comparesEqualTo(decimal(TICKET_TYPES.valid().get("price"))));
    }

    @Test
    @TmsLink("TC-TT-08")
    @Story("Read a ticket type")
    @DisplayName("GET .../ticket-types/{id} answers 404 when the ticket type belongs to another event")
    void ticketTypeOfAnotherEventIsNotFound() {
        // given
        long otherEventsTicketType = createTicketType(createEvent());
        long eventId = createEvent();

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().get(ApiPaths.TICKET_TYPE, eventId, otherEventsTicketType);

        // then
        response.then().spec(ResponseSpecs.error(SC_NOT_FOUND));
    }

    @Test
    @TmsLink("TC-TT-09")
    @Story("Update a ticket type")
    @DisplayName("PUT .../ticket-types/{id} replaces the ticket type's details")
    void updatesTicketType() {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);
        Map<String, Object> body = TICKET_TYPES.updated();

        // when
        Response response = given().spec(RequestSpecs.api())
                .body(body)
                .when().put(ApiPaths.TICKET_TYPE, eventId, ticketTypeId);

        // then
        response.then().statusCode(SC_OK)
                .body(matchesJsonSchemaInClasspath(Schemas.TICKET_TYPE))
                .body("capacity", equalTo(TICKET_TYPES.updated().get("capacity")));
        assertThat(decimal(response.path("price")), comparesEqualTo(decimal(TICKET_TYPES.updated().get("price"))));

        Response saved = given().spec(RequestSpecs.api())
                .when().get(ApiPaths.TICKET_TYPE, eventId, ticketTypeId);
        saved.then().statusCode(SC_OK)
                .body("name", equalTo(TICKET_TYPES.updated().get("name")))
                .body("capacity", equalTo(TICKET_TYPES.updated().get("capacity")));
        assertThat(decimal(saved.path("price")), comparesEqualTo(decimal(TICKET_TYPES.updated().get("price"))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidTicketTypes")
    @TmsLink("TC-TT-10")
    @Story("Update a ticket type")
    @DisplayName("PUT .../ticket-types/{id} refuses invalid details and names the field")
    void refusesInvalidUpdate(BodyCase invalid) {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);
        Map<String, Object> body = invalid.applyTo(TICKET_TYPES.updated());

        // when
        Response response = given().spec(RequestSpecs.api())
                .body(body)
                .when().put(ApiPaths.TICKET_TYPE, eventId, ticketTypeId);

        // then
        response.then().spec(ResponseSpecs.error(SC_BAD_REQUEST))
                .body("fields." + invalid.field(), notNullValue());
    }

    @Test
    @TmsLink("TC-TT-11")
    @Story("Update a ticket type")
    @DisplayName("PUT .../ticket-types/{id} answers 404 for an unknown ticket type")
    void updatingUnknownTicketTypeIsNotFound() {
        // given
        long eventId = createEvent();
        Map<String, Object> body = TICKET_TYPES.updated();
        long unknownTicketTypeId = deletedTicketTypeId(eventId);

        // when
        Response response = given().spec(RequestSpecs.api())
                .body(body)
                .when().put(ApiPaths.TICKET_TYPE, eventId, unknownTicketTypeId);

        // then
        response.then().spec(ResponseSpecs.error(SC_NOT_FOUND));
    }

    @Test
    @TmsLink("TC-TT-12")
    @Story("Delete a ticket type")
    @DisplayName("DELETE .../ticket-types/{id} removes the ticket type")
    void deletesTicketType() {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().delete(ApiPaths.TICKET_TYPE, eventId, ticketTypeId);

        // then
        response.then().statusCode(SC_NO_CONTENT)
                .body(emptyString());

        given().spec(RequestSpecs.api())
                .when().get(ApiPaths.TICKET_TYPE, eventId, ticketTypeId)
                .then().statusCode(SC_NOT_FOUND);
    }

    @Test
    @TmsLink("TC-TT-13")
    @Story("Delete a ticket type")
    @DisplayName("DELETE .../ticket-types/{id} answers 404 for an unknown ticket type")
    void deletingUnknownTicketTypeIsNotFound() {
        // given
        long eventId = createEvent();
        long unknownTicketTypeId = deletedTicketTypeId(eventId);

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().delete(ApiPaths.TICKET_TYPE, eventId, unknownTicketTypeId);

        // then
        response.then().spec(ResponseSpecs.error(SC_NOT_FOUND));
    }

    @Test
    @Disabled("D-01: a missing capacity gets the framework's default 400 body, without fields")
    @Issue("D-01")
    @TmsLink("TC-TT-14")
    @Story("Create a ticket type")
    @DisplayName("POST .../ticket-types without capacity names the field in its 400 answer")
    void missingCapacityNamesTheField() {
        // given
        Map<String, Object> body = new HashMap<>(TICKET_TYPES.valid());
        body.remove("capacity");
        long eventId = createEvent();

        // when
        Response response = given().spec(RequestSpecs.api())
                .body(body)
                .when().post(ApiPaths.TICKET_TYPES, eventId);

        // then
        response.then().spec(ResponseSpecs.error(SC_BAD_REQUEST))
                .body("fields.capacity", notNullValue());
    }
}
