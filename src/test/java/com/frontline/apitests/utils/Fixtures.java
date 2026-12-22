package com.frontline.apitests.utils;

import com.frontline.apitests.models.ResourceData;
import com.frontline.apitests.specs.RequestSpecs;
import io.restassured.response.Response;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.apache.http.HttpStatus.SC_CREATED;
import static org.apache.http.HttpStatus.SC_NO_CONTENT;
import static org.apache.http.HttpStatus.SC_OK;

/**
 * Creates the data a test needs through the API itself, so no test depends on the seed
 * data or on another test. Each helper checks the API's answer, so a broken set-up fails
 * loudly instead of producing a confusing failure later.
 */
public final class Fixtures {

    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    public static final ResourceData EVENTS = TestDataReader.fromJson("events.json", ResourceData.class);
    public static final ResourceData TICKET_TYPES = TestDataReader.fromJson("ticket-types.json", ResourceData.class);
    public static final ResourceData CLAIMS = TestDataReader.fromJson("claims.json", ResourceData.class);

    private Fixtures() {
    }

    public static long createEvent() {
        return given().spec(RequestSpecs.api())
                .body(EVENTS.valid())
                .post(ApiPaths.EVENTS)
                .then().statusCode(SC_CREATED)
                .extract().jsonPath().getLong("id");
    }

    public static long createTicketType(long eventId) {
        return createTicketType(eventId, ((Number) TICKET_TYPES.valid().get("capacity")).intValue());
    }

    public static long createTicketType(long eventId, int capacity) {
        Map<String, Object> body = new HashMap<>(TICKET_TYPES.valid());
        body.put("capacity", capacity);
        return given().spec(RequestSpecs.api())
                .body(body)
                .post(ApiPaths.TICKET_TYPES, eventId)
                .then().statusCode(SC_CREATED)
                .extract().jsonPath().getLong("id");
    }

    /** The id of an event that existed and was deleted, so it is certain not to exist. */
    public static long deletedEventId() {
        long eventId = createEvent();
        given().spec(RequestSpecs.api())
                .delete(ApiPaths.EVENT, eventId)
                .then().statusCode(SC_NO_CONTENT);
        return eventId;
    }

    /** The id of a ticket type of this event that was deleted. */
    public static long deletedTicketTypeId(long eventId) {
        long ticketTypeId = createTicketType(eventId);
        given().spec(RequestSpecs.api())
                .delete(ApiPaths.TICKET_TYPE, eventId, ticketTypeId)
                .then().statusCode(SC_NO_CONTENT);
        return ticketTypeId;
    }

    /** The valid claim body from the test data, for this ticket type. */
    public static Map<String, Object> claimBody(long ticketTypeId) {
        Map<String, Object> body = new HashMap<>(CLAIMS.valid());
        body.put("ticketTypeId", ticketTypeId);
        return body;
    }

    /** A new key for each purchase, as a real client would generate. */
    public static String newKey() {
        return UUID.randomUUID().toString();
    }

    /** A buyer name no other test uses, so a search by name finds only this test's claims. */
    public static String uniqueBuyerName() {
        return CLAIMS.valid().get("buyerName") + " " + UUID.randomUUID().toString().substring(0, 8);
    }

    public static Response postClaim(long eventId, Map<String, Object> body, String key) {
        return given().spec(RequestSpecs.api())
                .header(IDEMPOTENCY_KEY, key)
                .body(body)
                .post(ApiPaths.EVENT_CLAIMS, eventId);
    }

    /** Makes a claim that must succeed and returns its id. */
    public static long createClaim(long eventId, Map<String, Object> body) {
        return postClaim(eventId, body, newKey())
                .then().statusCode(SC_CREATED)
                .extract().jsonPath().getLong("id");
    }

    public static Response availability(long eventId, long ticketTypeId) {
        return given().spec(RequestSpecs.api())
                .get(ApiPaths.AVAILABILITY, eventId, ticketTypeId);
    }

    public static int claimedCount(long eventId, long ticketTypeId) {
        return availability(eventId, ticketTypeId).then().statusCode(SC_OK).extract().jsonPath().getInt("claimed");
    }

    public static int claimCountForEvent(long eventId) {
        return given().spec(RequestSpecs.api())
                .get(ApiPaths.EVENT_CLAIMS, eventId)
                .then().statusCode(SC_OK)
                .extract().jsonPath().getList("$").size();
    }
}
