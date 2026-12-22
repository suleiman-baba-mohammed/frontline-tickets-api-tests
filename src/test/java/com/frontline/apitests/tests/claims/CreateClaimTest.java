package com.frontline.apitests.tests.claims;

import com.frontline.apitests.base.BaseApiTest;
import com.frontline.apitests.models.BodyCase;
import com.frontline.apitests.specs.RequestSpecs;
import com.frontline.apitests.utils.Schemas;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import io.qameta.allure.TmsLink;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static com.frontline.apitests.utils.ApiPaths.EVENT_CLAIMS;
import static com.frontline.apitests.utils.Fixtures.CLAIMS;
import static com.frontline.apitests.utils.Fixtures.claimBody;
import static com.frontline.apitests.utils.Fixtures.claimCountForEvent;
import static com.frontline.apitests.utils.Fixtures.claimedCount;
import static com.frontline.apitests.utils.Fixtures.createClaim;
import static com.frontline.apitests.utils.Fixtures.createEvent;
import static com.frontline.apitests.utils.Fixtures.createTicketType;
import static com.frontline.apitests.utils.Fixtures.deletedEventId;
import static com.frontline.apitests.utils.Fixtures.newKey;
import static com.frontline.apitests.utils.Fixtures.postClaim;
import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.apache.http.HttpStatus.SC_BAD_REQUEST;
import static org.apache.http.HttpStatus.SC_CONFLICT;
import static org.apache.http.HttpStatus.SC_CREATED;
import static org.apache.http.HttpStatus.SC_NOT_FOUND;
import static org.apache.http.HttpStatus.SC_OK;
import static org.apache.http.HttpStatus.SC_UNPROCESSABLE_ENTITY;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.comparesEqualTo;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

@Feature("Claims")
class CreateClaimTest extends BaseApiTest {

    /** The API's configured maximum per claim ({@code frontline.claims.max-quantity}). */
    private static final int MAX_QUANTITY = 100;

    /** How many tickets the valid claim in the test data takes. */
    private static final int QUANTITY = (Integer) CLAIMS.valid().get("quantity");

    private static final String REPLAYED_HEADER = "Idempotent-Replayed";
    private static final String SOLD_OUT = "SOLD_OUT";

    static List<BodyCase> invalidClaims() {
        return CLAIMS.invalid();
    }

    static List<BodyCase> acceptedClaims() {
        return CLAIMS.accepted();
    }

    @Test
    @TmsLink("TC-CLM-01")
    @Story("Claim tickets")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("POST .../claims issues the tickets and points Location at the claim")
    void claimsTickets() {
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);
        Map<String, Object> body = claimBody(ticketTypeId);

        Response response = postClaim(eventId, body, newKey())
                .then().statusCode(SC_CREATED)
                .body(matchesJsonSchemaInClasspath(Schemas.CLAIM))
                .header(REPLAYED_HEADER, nullValue())
                .body("eventId", equalTo((int) eventId))
                .body("ticketTypeId", equalTo((int) ticketTypeId))
                .body("quantity", equalTo(QUANTITY))
                .body("buyerName", equalTo(body.get("buyerName")))
                .body("status", equalTo("CONFIRMED"))
                .body("cancelledAt", nullValue())
                .extract().response();

        BigDecimal unitPrice = response.jsonPath().get("unitPrice");
        BigDecimal totalPrice = response.jsonPath().get("totalPrice");
        int quantity = response.jsonPath().getInt("quantity");
        assertThat(totalPrice, comparesEqualTo(unitPrice.multiply(BigDecimal.valueOf(quantity))));

        long claimId = response.jsonPath().getLong("id");
        String location = response.header("Location");
        assertThat(location, endsWith("/api/claims/" + claimId));

        given().spec(RequestSpecs.api())
                .when().get(location)
                .then().statusCode(SC_OK)
                .body("id", equalTo((int) claimId));
    }

    @Test
    @TmsLink("TC-CLM-02")
    @Story("Retry safety")
    @Severity(SeverityLevel.BLOCKER)
    @DisplayName("POST .../claims sent twice with the same key issues no second ticket")
    void retryWithSameKeyIssuesNoSecondTicket() {
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);
        Map<String, Object> body = claimBody(ticketTypeId);
        String key = newKey();

        Response first = postClaim(eventId, body, key)
                .then().statusCode(SC_CREATED)
                .header(REPLAYED_HEADER, nullValue())
                .extract().response();

        postClaim(eventId, body, key)
                .then().statusCode(SC_CREATED)
                .body(matchesJsonSchemaInClasspath(Schemas.CLAIM))
                .header(REPLAYED_HEADER, equalTo("true"))
                .header("Location", equalTo(first.header("Location")))
                .body("id", equalTo(first.jsonPath().getInt("id")));

        // The proof is the state afterwards: one claim, and its tickets counted once.
        assertThat(claimCountForEvent(eventId), equalTo(1));
        assertThat(claimedCount(eventId, ticketTypeId), equalTo(QUANTITY));
    }

    @Test
    @TmsLink("TC-CLM-03")
    @Story("Retry safety")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("POST .../claims refuses a key reused for a different request")
    void refusesKeyReusedForDifferentRequest() {
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);
        Map<String, Object> body = claimBody(ticketTypeId);
        String key = newKey();
        postClaim(eventId, body, key).then().statusCode(SC_CREATED);

        Map<String, Object> different = claimBody(ticketTypeId);
        different.put("quantity", QUANTITY + 1);

        postClaim(eventId, different, key)
                .then().statusCode(SC_UNPROCESSABLE_ENTITY)
                .body(matchesJsonSchemaInClasspath(Schemas.ERROR))
                .body("code", equalTo("IDEMPOTENCY_KEY_REUSED"));

        assertThat(claimCountForEvent(eventId), equalTo(1));
    }

    @Test
    @TmsLink("TC-CLM-04")
    @Story("Sold out")
    @Severity(SeverityLevel.BLOCKER)
    @DisplayName("POST .../claims refuses a sold-out ticket type and takes nothing")
    void refusesSoldOutTicketType() {
        long eventId = createEvent();
        int capacity = QUANTITY;
        long ticketTypeId = createTicketType(eventId, capacity);
        createClaim(eventId, claimBody(ticketTypeId));

        Map<String, Object> oneMore = claimBody(ticketTypeId);
        oneMore.put("quantity", 1);

        postClaim(eventId, oneMore, newKey())
                .then().statusCode(SC_CONFLICT)
                .body(matchesJsonSchemaInClasspath(Schemas.ERROR))
                .body("code", equalTo(SOLD_OUT))
                .body("remaining", equalTo(0));

        assertThat(claimCountForEvent(eventId), equalTo(1));
        assertThat(claimedCount(eventId, ticketTypeId), equalTo(capacity));
    }

    @Test
    @TmsLink("TC-CLM-05")
    @Story("Sold out")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("POST .../claims refuses more tickets than are left and says how many remain")
    void refusesMoreTicketsThanLeft() {
        long eventId = createEvent();
        int capacity = QUANTITY + 1;
        long ticketTypeId = createTicketType(eventId, capacity);
        createClaim(eventId, claimBody(ticketTypeId));

        postClaim(eventId, claimBody(ticketTypeId), newKey())
                .then().statusCode(SC_CONFLICT)
                .body(matchesJsonSchemaInClasspath(Schemas.ERROR))
                .body("code", equalTo(SOLD_OUT))
                .body("remaining", equalTo(capacity - QUANTITY));

        assertThat(claimedCount(eventId, ticketTypeId), equalTo(QUANTITY));
    }

    @Test
    @TmsLink("TC-CLM-06")
    @Story("Claim tickets")
    @DisplayName("POST .../claims without an Idempotency-Key is refused")
    void refusesClaimWithoutKey() {
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);

        given().spec(RequestSpecs.api())
                .body(claimBody(ticketTypeId))
                .when().post(EVENT_CLAIMS, eventId)
                .then().statusCode(SC_BAD_REQUEST)
                .body(matchesJsonSchemaInClasspath(Schemas.ERROR))
                .body("fields.Idempotency-Key", notNullValue());

        assertThat(claimCountForEvent(eventId), equalTo(0));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidClaims")
    @TmsLink("TC-CLM-07")
    @Story("Claim tickets")
    @DisplayName("POST .../claims refuses an invalid claim, names the field and takes nothing")
    void refusesInvalidClaim(BodyCase invalid) {
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId, MAX_QUANTITY + 1);

        postClaim(eventId, invalid.applyTo(claimBody(ticketTypeId)), newKey())
                .then().statusCode(SC_BAD_REQUEST)
                .body(matchesJsonSchemaInClasspath(Schemas.ERROR))
                .body("fields." + invalid.field(), notNullValue());

        assertThat(claimCountForEvent(eventId), equalTo(0));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("acceptedClaims")
    @TmsLink("TC-CLM-08")
    @Story("Claim tickets")
    @DisplayName("POST .../claims accepts values at the edge of the rules")
    void acceptsBoundaryValues(BodyCase accepted) {
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId, MAX_QUANTITY);

        postClaim(eventId, accepted.applyTo(claimBody(ticketTypeId)), newKey())
                .then().statusCode(SC_CREATED)
                .body(matchesJsonSchemaInClasspath(Schemas.CLAIM));
    }

    @Test
    @TmsLink("TC-CLM-09")
    @Story("Claim tickets")
    @DisplayName("POST .../claims answers 404 for an unknown event")
    void claimForUnknownEventIsNotFound() {
        long ticketTypeId = createTicketType(createEvent());

        postClaim(deletedEventId(), claimBody(ticketTypeId), newKey())
                .then().statusCode(SC_NOT_FOUND)
                .body(matchesJsonSchemaInClasspath(Schemas.ERROR));
    }

    @Test
    @TmsLink("TC-CLM-10")
    @Story("Claim tickets")
    @DisplayName("POST .../claims refuses a ticket type that belongs to another event")
    void refusesTicketTypeOfAnotherEvent() {
        long eventId = createEvent();
        long otherEventsTicketType = createTicketType(createEvent());

        postClaim(eventId, claimBody(otherEventsTicketType), newKey())
                .then().statusCode(SC_UNPROCESSABLE_ENTITY)
                .body(matchesJsonSchemaInClasspath(Schemas.ERROR))
                .body("code", equalTo("TICKET_TYPE_NOT_IN_EVENT"))
                .body("fields.ticketTypeId", notNullValue());

        assertThat(claimCountForEvent(eventId), equalTo(0));
    }
}
