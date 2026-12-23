package com.frontline.apitests.tests.claims;

import com.frontline.apitests.base.BaseApiTest;
import com.frontline.apitests.specs.RequestSpecs;
import com.frontline.apitests.specs.ResponseSpecs;
import com.frontline.apitests.utils.ApiPaths;
import com.frontline.apitests.utils.Schemas;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import io.qameta.allure.TmsLink;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static com.frontline.apitests.utils.Fixtures.cancelClaim;
import static com.frontline.apitests.utils.Fixtures.createClaim;
import static com.frontline.apitests.utils.Fixtures.createEvent;
import static com.frontline.apitests.utils.Fixtures.createTicketType;
import static com.frontline.apitests.utils.Fixtures.deleteEvent;
import static com.frontline.apitests.utils.Fixtures.deletedEventId;
import static com.frontline.apitests.utils.TestData.EVENTS;
import static com.frontline.apitests.utils.TestData.QUANTITY;
import static com.frontline.apitests.utils.TestData.TICKET_TYPES;
import static com.frontline.apitests.utils.TestData.claimBody;
import static com.frontline.apitests.utils.TestData.decimal;
import static com.frontline.apitests.utils.TestData.uniqueBuyerName;
import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.apache.http.HttpStatus.SC_NOT_FOUND;
import static org.apache.http.HttpStatus.SC_OK;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.comparesEqualTo;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;

@Feature("Claims")
class ReadClaimTest extends BaseApiTest {

    @Test
    @TmsLink("TC-CLM-11")
    @Story("Read a claim")
    @DisplayName("GET /api/claims/{claimId} returns the claim")
    void readsClaim() {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);
        Map<String, Object> body = claimBody(ticketTypeId);
        long claimId = createClaim(eventId, body);

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().get(ApiPaths.CLAIM, claimId);

        // then
        response.then().statusCode(SC_OK)
                .body(matchesJsonSchemaInClasspath(Schemas.CLAIM))
                .body("id", equalTo((int) claimId))
                .body("eventId", equalTo((int) eventId))
                .body("ticketTypeId", equalTo((int) ticketTypeId))
                .body("quantity", equalTo(QUANTITY))
                .body("buyerName", equalTo(body.get("buyerName")))
                .body("status", equalTo("CONFIRMED"));
        BigDecimal price = decimal(TICKET_TYPES.valid().get("price"));
        assertThat(decimal(response.path("unitPrice")), comparesEqualTo(price));
        assertThat(decimal(response.path("totalPrice")),
                comparesEqualTo(price.multiply(BigDecimal.valueOf(QUANTITY))));
    }

    @Test
    @TmsLink("TC-CLM-12")
    @Story("Read a claim")
    @DisplayName("GET /api/claims/{claimId} answers 404 for an unknown claim")
    void unknownClaimIsNotFound() {
        // given
        long eventId = createEvent();
        long newestClaimId = createClaim(eventId, claimBody(createTicketType(eventId)));

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().get(ApiPaths.CLAIM, newestClaimId + 1);

        // then
        response.then().spec(ResponseSpecs.error(SC_NOT_FOUND));
    }

    @Test
    @TmsLink("TC-CLM-13")
    @Story("List claims")
    @DisplayName("GET .../claims lists exactly this event's claims")
    void listsClaimsOfEvent() {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);
        long firstClaim = createClaim(eventId, claimBody(ticketTypeId));
        long secondClaim = createClaim(eventId, claimBody(ticketTypeId));

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().get(ApiPaths.EVENT_CLAIMS, eventId);

        // then
        response.then().statusCode(SC_OK)
                .body(matchesJsonSchemaInClasspath(Schemas.CLAIM_LIST))
                .body("id", containsInAnyOrder((int) firstClaim, (int) secondClaim));
    }

    @Test
    @TmsLink("TC-CLM-14")
    @Story("List claims")
    @DisplayName("GET .../claims answers 404 for an unknown event")
    void listingForUnknownEventIsNotFound() {
        // given
        long unknownEventId = deletedEventId();

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().get(ApiPaths.EVENT_CLAIMS, unknownEventId);

        // then
        response.then().spec(ResponseSpecs.error(SC_NOT_FOUND));
    }

    @Test
    @TmsLink("TC-CLM-15")
    @Story("List claims")
    @DisplayName("GET /api/claims?buyerName= finds only that buyer's claims")
    void findsClaimsByBuyerName() {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);
        String buyer = uniqueBuyerName();
        long firstClaim = createClaim(eventId, claimBy(buyer, ticketTypeId));
        long secondClaim = createClaim(eventId, claimBy(buyer, ticketTypeId));
        createClaim(eventId, claimBy(uniqueBuyerName(), ticketTypeId));

        // when
        Response response = given().spec(RequestSpecs.api())
                .queryParam("buyerName", buyer)
                .when().get(ApiPaths.CLAIMS);

        // then
        response.then().statusCode(SC_OK)
                .body(matchesJsonSchemaInClasspath(Schemas.CLAIM_LIST))
                .body("$", hasSize(2))
                .body("id", containsInAnyOrder((int) firstClaim, (int) secondClaim))
                .body("buyerName", everyItem(equalTo(buyer)));
    }

    @Test
    @TmsLink("TC-CLM-16")
    @Story("Read a claim")
    @DisplayName("GET /api/claims/{claimId} still returns a claim after its event is deleted")
    void claimIsKeptAfterEventIsDeleted() {
        // given
        long eventId = createEvent();
        long claimId = createClaim(eventId, claimBody(createTicketType(eventId)));
        deleteEvent(eventId);

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().get(ApiPaths.CLAIM, claimId);

        // then
        response.then().statusCode(SC_OK)
                .body(matchesJsonSchemaInClasspath(Schemas.CLAIM))
                .body("eventName", equalTo(EVENTS.valid().get("name")));
    }

    @Test
    @TmsLink("TC-CLM-21")
    @Story("List claims")
    @DisplayName("GET /api/claims without a filter lists the claims of every event")
    void listsClaimsOfEveryEvent() {
        // given
        long firstEventId = createEvent();
        long secondEventId = createEvent();
        long firstClaim = createClaim(firstEventId, claimBody(createTicketType(firstEventId)));
        long secondClaim = createClaim(secondEventId, claimBody(createTicketType(secondEventId)));

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().get(ApiPaths.CLAIMS);

        // then
        response.then().statusCode(SC_OK)
                .body(matchesJsonSchemaInClasspath(Schemas.CLAIM_LIST))
                .body("id", hasItems((int) firstClaim, (int) secondClaim));
    }

    @Test
    @TmsLink("TC-CLM-22")
    @Story("List claims")
    @DisplayName("GET .../claims still lists a cancelled claim")
    void listsCancelledClaim() {
        // given
        long eventId = createEvent();
        long claimId = createClaim(eventId, claimBody(createTicketType(eventId)));
        cancelClaim(claimId);

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().get(ApiPaths.EVENT_CLAIMS, eventId);

        // then
        response.then().statusCode(SC_OK)
                .body(matchesJsonSchemaInClasspath(Schemas.CLAIM_LIST))
                .body("id", contains((int) claimId))
                .body("status", contains("CANCELLED"));
    }

    private static Map<String, Object> claimBy(String buyerName, long ticketTypeId) {
        Map<String, Object> body = claimBody(ticketTypeId);
        body.put("buyerName", buyerName);
        return body;
    }
}
