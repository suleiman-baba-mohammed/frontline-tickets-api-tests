package com.frontline.apitests.tests.claims;

import com.frontline.apitests.base.BaseApiTest;
import com.frontline.apitests.models.BodyCase;
import com.frontline.apitests.specs.RequestSpecs;
import com.frontline.apitests.specs.ResponseSpecs;
import com.frontline.apitests.utils.ApiPaths;
import com.frontline.apitests.utils.Schemas;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import io.qameta.allure.TmsLink;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static com.frontline.apitests.utils.Fixtures.cancelClaim;
import static com.frontline.apitests.utils.Fixtures.claimCountForEvent;
import static com.frontline.apitests.utils.Fixtures.claimedCount;
import static com.frontline.apitests.utils.Fixtures.createClaim;
import static com.frontline.apitests.utils.Fixtures.createEvent;
import static com.frontline.apitests.utils.Fixtures.createTicketType;
import static com.frontline.apitests.utils.Fixtures.deletedEventId;
import static com.frontline.apitests.utils.TestData.CLAIMS;
import static com.frontline.apitests.utils.TestData.QUANTITY;
import static com.frontline.apitests.utils.TestData.TICKET_TYPES;
import static com.frontline.apitests.utils.TestData.claimBody;
import static com.frontline.apitests.utils.TestData.decimal;
import static com.frontline.apitests.utils.TestData.newKey;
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

    /** The longest Idempotency-Key the API accepts, from its OpenAPI description. */
    private static final int MAX_KEY_LENGTH = 255;

    private static final String REPLAYED_HEADER = "Idempotent-Replayed";
    private static final String SOLD_OUT = "SOLD_OUT";

    static List<BodyCase> invalidClaims() {
        return CLAIMS.invalid();
    }

    static List<BodyCase> acceptedClaims() {
        return CLAIMS.accepted();
    }

    static List<BodyCase> differentClaims() {
        return CLAIMS.different();
    }

    static List<Named<String>> invalidKeys() {
        return List.of(
                Named.of("key is blank", " "),
                Named.of("key is 256 characters", newKey(MAX_KEY_LENGTH + 1)));
    }

    @Test
    @TmsLink("TC-CLM-01")
    @Story("Claim tickets")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("POST .../claims issues the tickets and points Location at the claim")
    void claimsTickets() {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);
        Map<String, Object> body = claimBody(ticketTypeId);

        // when
        Response response = given().spec(RequestSpecs.claim(body, newKey()))
                .when().post(ApiPaths.EVENT_CLAIMS, eventId);

        // then
        response.then().statusCode(SC_CREATED)
                .body(matchesJsonSchemaInClasspath(Schemas.CLAIM))
                .header(REPLAYED_HEADER, nullValue())
                .body("eventId", equalTo((int) eventId))
                .body("ticketTypeId", equalTo((int) ticketTypeId))
                .body("quantity", equalTo(QUANTITY))
                .body("buyerName", equalTo(body.get("buyerName")))
                .body("status", equalTo("CONFIRMED"))
                .body("cancelledAt", nullValue());

        BigDecimal price = decimal(TICKET_TYPES.valid().get("price"));
        assertThat(decimal(response.path("unitPrice")), comparesEqualTo(price));
        assertThat(decimal(response.path("totalPrice")),
                comparesEqualTo(price.multiply(BigDecimal.valueOf(QUANTITY))));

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
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);
        Map<String, Object> body = claimBody(ticketTypeId);
        String key = newKey();
        Response first = given().spec(RequestSpecs.claim(body, key))
                .when().post(ApiPaths.EVENT_CLAIMS, eventId);
        first.then().statusCode(SC_CREATED)
                .header("Location", notNullValue())
                .header(REPLAYED_HEADER, nullValue());

        // when
        Response retry = given().spec(RequestSpecs.claim(body, key))
                .when().post(ApiPaths.EVENT_CLAIMS, eventId);

        // then
        retry.then().statusCode(SC_CREATED)
                .body(matchesJsonSchemaInClasspath(Schemas.CLAIM))
                .header(REPLAYED_HEADER, equalTo("true"))
                .header("Location", equalTo(first.header("Location")));
        // Two answers from the same API, so a new field appears in both and breaks nothing.
        assertThat(retry.jsonPath().getMap("$"), equalTo(first.jsonPath().getMap("$")));
        // The proof is the state afterwards: one claim, and its tickets counted once.
        assertThat(claimCountForEvent(eventId), equalTo(1));
        assertThat(claimedCount(eventId, ticketTypeId), equalTo(QUANTITY));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("differentClaims")
    @TmsLink("TC-CLM-03")
    @Story("Retry safety")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("POST .../claims refuses a key reused for a different request")
    void refusesKeyReusedForDifferentRequest(BodyCase different) {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);
        String key = newKey();
        given().spec(RequestSpecs.claim(claimBody(ticketTypeId), key))
                .when().post(ApiPaths.EVENT_CLAIMS, eventId)
                .then().statusCode(SC_CREATED);
        Map<String, Object> body = different.applyTo(claimBody(ticketTypeId));

        // when
        Response response = given().spec(RequestSpecs.claim(body, key))
                .when().post(ApiPaths.EVENT_CLAIMS, eventId);

        // then
        response.then().spec(ResponseSpecs.error(SC_UNPROCESSABLE_ENTITY))
                .body("code", equalTo("IDEMPOTENCY_KEY_REUSED"));
        assertThat(claimCountForEvent(eventId), equalTo(1));
    }

    @Test
    @TmsLink("TC-CLM-04")
    @Story("Sold out")
    @Severity(SeverityLevel.BLOCKER)
    @DisplayName("POST .../claims refuses a sold-out ticket type and takes nothing")
    void refusesSoldOutTicketType() {
        // given
        long eventId = createEvent();
        int capacity = QUANTITY;
        long ticketTypeId = createTicketType(eventId, capacity);
        createClaim(eventId, claimBody(ticketTypeId));
        Map<String, Object> oneMore = claimBody(ticketTypeId);
        oneMore.put("quantity", 1);

        // when
        Response response = given().spec(RequestSpecs.claim(oneMore, newKey()))
                .when().post(ApiPaths.EVENT_CLAIMS, eventId);

        // then
        response.then().spec(ResponseSpecs.error(SC_CONFLICT))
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
        // given
        long eventId = createEvent();
        int capacity = QUANTITY + 1;
        long ticketTypeId = createTicketType(eventId, capacity);
        createClaim(eventId, claimBody(ticketTypeId));

        // when
        Response response = given().spec(RequestSpecs.claim(claimBody(ticketTypeId), newKey()))
                .when().post(ApiPaths.EVENT_CLAIMS, eventId);

        // then
        response.then().spec(ResponseSpecs.error(SC_CONFLICT))
                .body("code", equalTo(SOLD_OUT))
                .body("remaining", equalTo(capacity - QUANTITY));
        assertThat(claimedCount(eventId, ticketTypeId), equalTo(QUANTITY));
    }

    @Test
    @TmsLink("TC-CLM-06")
    @Story("Claim tickets")
    @DisplayName("POST .../claims without an Idempotency-Key is refused")
    void refusesClaimWithoutKey() {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);

        // when
        Response response = given().spec(RequestSpecs.api())
                .body(claimBody(ticketTypeId))
                .when().post(ApiPaths.EVENT_CLAIMS, eventId);

        // then
        response.then().spec(ResponseSpecs.error(SC_BAD_REQUEST))
                .body("fields.Idempotency-Key", notNullValue());
        assertThat(claimCountForEvent(eventId), equalTo(0));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidClaims")
    @TmsLink("TC-CLM-07")
    @Story("Claim tickets")
    @DisplayName("POST .../claims refuses an invalid claim, names the field and takes nothing")
    void refusesInvalidClaim(BodyCase invalid) {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId, MAX_QUANTITY + 1);
        Map<String, Object> body = invalid.applyTo(claimBody(ticketTypeId));

        // when
        Response response = given().spec(RequestSpecs.claim(body, newKey()))
                .when().post(ApiPaths.EVENT_CLAIMS, eventId);

        // then
        response.then().spec(ResponseSpecs.error(SC_BAD_REQUEST))
                .body("fields." + invalid.field(), notNullValue());
        assertThat(claimCountForEvent(eventId), equalTo(0));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("acceptedClaims")
    @TmsLink("TC-CLM-08")
    @Story("Claim tickets")
    @DisplayName("POST .../claims accepts values at the edge of the rules")
    void acceptsBoundaryValues(BodyCase accepted) {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId, MAX_QUANTITY);
        Map<String, Object> body = accepted.applyTo(claimBody(ticketTypeId));

        // when
        Response response = given().spec(RequestSpecs.claim(body, newKey()))
                .when().post(ApiPaths.EVENT_CLAIMS, eventId);

        // then
        response.then().statusCode(SC_CREATED)
                .body(matchesJsonSchemaInClasspath(Schemas.CLAIM));
    }

    @Test
    @TmsLink("TC-CLM-09")
    @Story("Claim tickets")
    @DisplayName("POST .../claims answers 404 for an unknown event")
    void claimForUnknownEventIsNotFound() {
        // given
        long ticketTypeId = createTicketType(createEvent());
        long unknownEventId = deletedEventId();

        // when
        Response response = given().spec(RequestSpecs.claim(claimBody(ticketTypeId), newKey()))
                .when().post(ApiPaths.EVENT_CLAIMS, unknownEventId);

        // then
        response.then().spec(ResponseSpecs.error(SC_NOT_FOUND));
    }

    @Test
    @TmsLink("TC-CLM-10")
    @Story("Claim tickets")
    @DisplayName("POST .../claims refuses a ticket type that belongs to another event")
    void refusesTicketTypeOfAnotherEvent() {
        // given
        long eventId = createEvent();
        long otherEventsTicketType = createTicketType(createEvent());

        // when
        Response response = given().spec(RequestSpecs.claim(claimBody(otherEventsTicketType), newKey()))
                .when().post(ApiPaths.EVENT_CLAIMS, eventId);

        // then
        response.then().spec(ResponseSpecs.error(SC_UNPROCESSABLE_ENTITY))
                .body("code", equalTo("TICKET_TYPE_NOT_IN_EVENT"))
                .body("fields.ticketTypeId", notNullValue());
        assertThat(claimCountForEvent(eventId), equalTo(0));
    }

    @Test
    @TmsLink("TC-CLM-20")
    @Story("Retry safety")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("POST .../claims accepts a refused claim's key again once tickets are free")
    void refusedClaimCanBeRetriedWithTheSameKey() {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId, QUANTITY);
        Map<String, Object> body = claimBody(ticketTypeId);
        long earlierClaimId = createClaim(eventId, body);
        String key = newKey();
        given().spec(RequestSpecs.claim(body, key))
                .when().post(ApiPaths.EVENT_CLAIMS, eventId)
                .then().statusCode(SC_CONFLICT);
        cancelClaim(earlierClaimId);

        // when
        Response response = given().spec(RequestSpecs.claim(body, key))
                .when().post(ApiPaths.EVENT_CLAIMS, eventId);

        // then
        response.then().statusCode(SC_CREATED)
                .header(REPLAYED_HEADER, nullValue())
                .body("status", equalTo("CONFIRMED"));
        assertThat(claimedCount(eventId, ticketTypeId), equalTo(QUANTITY));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidKeys")
    @TmsLink("TC-CLM-23")
    @Story("Claim tickets")
    @DisplayName("POST .../claims refuses an invalid Idempotency-Key and takes nothing")
    void refusesInvalidKey(String key) {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);

        // when
        Response response = given().spec(RequestSpecs.claim(claimBody(ticketTypeId), key))
                .when().post(ApiPaths.EVENT_CLAIMS, eventId);

        // then
        response.then().spec(ResponseSpecs.error(SC_BAD_REQUEST))
                .body("fields.Idempotency-Key", notNullValue());
        assertThat(claimCountForEvent(eventId), equalTo(0));
    }

    @Test
    @TmsLink("TC-CLM-24")
    @Story("Claim tickets")
    @DisplayName("POST .../claims accepts an Idempotency-Key of the longest allowed length")
    void acceptsLongestKey() {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);

        // when
        Response response = given().spec(RequestSpecs.claim(claimBody(ticketTypeId), newKey(MAX_KEY_LENGTH)))
                .when().post(ApiPaths.EVENT_CLAIMS, eventId);

        // then
        response.then().statusCode(SC_CREATED)
                .header(REPLAYED_HEADER, nullValue());
    }
}
