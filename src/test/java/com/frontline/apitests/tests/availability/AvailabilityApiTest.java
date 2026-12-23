package com.frontline.apitests.tests.availability;

import com.frontline.apitests.base.BaseApiTest;
import com.frontline.apitests.specs.RequestSpecs;
import com.frontline.apitests.utils.ApiPaths;
import com.frontline.apitests.utils.Schemas;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import io.qameta.allure.TmsLink;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.frontline.apitests.utils.Fixtures.createClaim;
import static com.frontline.apitests.utils.Fixtures.createEvent;
import static com.frontline.apitests.utils.Fixtures.createTicketType;
import static com.frontline.apitests.utils.Fixtures.deletedTicketTypeId;
import static com.frontline.apitests.utils.TestData.CAPACITY;
import static com.frontline.apitests.utils.TestData.QUANTITY;
import static com.frontline.apitests.utils.TestData.claimBody;
import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.apache.http.HttpStatus.SC_NOT_FOUND;
import static org.apache.http.HttpStatus.SC_OK;
import static org.hamcrest.Matchers.equalTo;

@Feature("Availability")
class AvailabilityApiTest extends BaseApiTest {

    @Test
    @TmsLink("TC-AVL-01")
    @Story("Show availability")
    @DisplayName("GET .../availability shows every ticket left for a new ticket type")
    void newTicketTypeHasEveryTicketLeft() {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().get(ApiPaths.AVAILABILITY, eventId, ticketTypeId);

        // then
        response.then().statusCode(SC_OK)
                .body(matchesJsonSchemaInClasspath(Schemas.AVAILABILITY))
                .body("ticketTypeId", equalTo((int) ticketTypeId))
                .body("capacity", equalTo(CAPACITY))
                .body("claimed", equalTo(0))
                .body("remaining", equalTo(CAPACITY));
    }

    @Test
    @TmsLink("TC-AVL-02")
    @Story("Show availability")
    @DisplayName("GET .../availability counts the tickets a claim took")
    void countsClaimedTickets() {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);
        createClaim(eventId, claimBody(ticketTypeId));

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().get(ApiPaths.AVAILABILITY, eventId, ticketTypeId);

        // then
        response.then().statusCode(SC_OK)
                .body("claimed", equalTo(QUANTITY))
                .body("remaining", equalTo(CAPACITY - QUANTITY));
    }

    @Test
    @TmsLink("TC-AVL-03")
    @Story("Show availability")
    @DisplayName("GET .../availability answers 404 for an unknown ticket type")
    void unknownTicketTypeIsNotFound() {
        // given
        long eventId = createEvent();
        long unknownTicketTypeId = deletedTicketTypeId(eventId);

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().get(ApiPaths.AVAILABILITY, eventId, unknownTicketTypeId);

        // then
        response.then().statusCode(SC_NOT_FOUND)
                .body(matchesJsonSchemaInClasspath(Schemas.ERROR));
    }
}
