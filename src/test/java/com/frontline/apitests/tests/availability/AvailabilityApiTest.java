package com.frontline.apitests.tests.availability;

import com.frontline.apitests.base.BaseApiTest;
import com.frontline.apitests.utils.Schemas;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import io.qameta.allure.TmsLink;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.frontline.apitests.utils.Fixtures.CLAIMS;
import static com.frontline.apitests.utils.Fixtures.TICKET_TYPES;
import static com.frontline.apitests.utils.Fixtures.availability;
import static com.frontline.apitests.utils.Fixtures.claimBody;
import static com.frontline.apitests.utils.Fixtures.createClaim;
import static com.frontline.apitests.utils.Fixtures.createEvent;
import static com.frontline.apitests.utils.Fixtures.createTicketType;
import static com.frontline.apitests.utils.Fixtures.deletedTicketTypeId;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.apache.http.HttpStatus.SC_NOT_FOUND;
import static org.apache.http.HttpStatus.SC_OK;
import static org.hamcrest.Matchers.equalTo;

@Feature("Availability")
class AvailabilityApiTest extends BaseApiTest {

    private static final int CAPACITY = (Integer) TICKET_TYPES.valid().get("capacity");
    private static final int QUANTITY = (Integer) CLAIMS.valid().get("quantity");

    @Test
    @TmsLink("TC-AVL-01")
    @Story("Show availability")
    @DisplayName("GET .../availability shows every ticket left for a new ticket type")
    void newTicketTypeHasEveryTicketLeft() {
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);

        availability(eventId, ticketTypeId)
                .then().statusCode(SC_OK)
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
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);
        createClaim(eventId, claimBody(ticketTypeId));

        availability(eventId, ticketTypeId)
                .then().statusCode(SC_OK)
                .body("claimed", equalTo(QUANTITY))
                .body("remaining", equalTo(CAPACITY - QUANTITY));
    }

    @Test
    @TmsLink("TC-AVL-03")
    @Story("Show availability")
    @DisplayName("GET .../availability answers 404 for an unknown ticket type")
    void unknownTicketTypeIsNotFound() {
        long eventId = createEvent();

        availability(eventId, deletedTicketTypeId(eventId))
                .then().statusCode(SC_NOT_FOUND)
                .body(matchesJsonSchemaInClasspath(Schemas.ERROR));
    }
}
