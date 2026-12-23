package com.frontline.apitests.utils;

import com.frontline.apitests.specs.RequestSpecs;

import java.util.HashMap;
import java.util.Map;

import static com.frontline.apitests.utils.TestData.CAPACITY;
import static com.frontline.apitests.utils.TestData.EVENTS;
import static com.frontline.apitests.utils.TestData.TICKET_TYPES;
import static com.frontline.apitests.utils.TestData.newKey;
import static io.restassured.RestAssured.given;
import static org.apache.http.HttpStatus.SC_CREATED;
import static org.apache.http.HttpStatus.SC_NO_CONTENT;
import static org.apache.http.HttpStatus.SC_OK;

/**
 * Puts the API in the state a test needs, and reads that state back, through the API itself.
 * So no test depends on the seed data or on another test. Each helper checks the API's answer,
 * so a broken set-up fails here instead of causing a confusing failure later.
 */
public final class Fixtures {

    private Fixtures() {
    }

    public static long createEvent() {
        return given().spec(RequestSpecs.api()).body(EVENTS.valid())
                .when().post(ApiPaths.EVENTS)
                .then().statusCode(SC_CREATED)
                .extract().jsonPath().getLong("id");
    }

    public static long createTicketType(long eventId) {
        return createTicketType(eventId, CAPACITY);
    }

    public static long createTicketType(long eventId, int capacity) {
        Map<String, Object> body = new HashMap<>(TICKET_TYPES.valid());
        body.put("capacity", capacity);
        return given().spec(RequestSpecs.api()).body(body)
                .when().post(ApiPaths.TICKET_TYPES, eventId)
                .then().statusCode(SC_CREATED)
                .extract().jsonPath().getLong("id");
    }

    /** Makes a claim with a new key and returns its id. */
    public static long createClaim(long eventId, Map<String, Object> body) {
        return given().spec(RequestSpecs.claim(body, newKey()))
                .when().post(ApiPaths.EVENT_CLAIMS, eventId)
                .then().statusCode(SC_CREATED)
                .extract().jsonPath().getLong("id");
    }

    /** Cancels a claim and returns when it was cancelled. */
    public static String cancelClaim(long claimId) {
        return given().spec(RequestSpecs.api())
                .when().post(ApiPaths.CANCELLATION, claimId)
                .then().statusCode(SC_OK)
                .extract().jsonPath().getString("cancelledAt");
    }

    public static void deleteEvent(long eventId) {
        given().spec(RequestSpecs.api())
                .when().delete(ApiPaths.EVENT, eventId)
                .then().statusCode(SC_NO_CONTENT);
    }

    /** The id of an event that existed and was deleted, so it is certain not to exist. */
    public static long deletedEventId() {
        long eventId = createEvent();
        deleteEvent(eventId);
        return eventId;
    }

    /** The id of a ticket type of this event that was deleted. */
    public static long deletedTicketTypeId(long eventId) {
        long ticketTypeId = createTicketType(eventId);
        given().spec(RequestSpecs.api())
                .when().delete(ApiPaths.TICKET_TYPE, eventId, ticketTypeId)
                .then().statusCode(SC_NO_CONTENT);
        return ticketTypeId;
    }

    /** How many tickets of this type the API counts as taken. */
    public static int claimedCount(long eventId, long ticketTypeId) {
        return given().spec(RequestSpecs.api())
                .when().get(ApiPaths.AVAILABILITY, eventId, ticketTypeId)
                .then().statusCode(SC_OK)
                .extract().jsonPath().getInt("claimed");
    }

    /** How many claims the API lists for this event. */
    public static int claimCountForEvent(long eventId) {
        return given().spec(RequestSpecs.api())
                .when().get(ApiPaths.EVENT_CLAIMS, eventId)
                .then().statusCode(SC_OK)
                .extract().jsonPath().getList("$").size();
    }
}
