package com.frontline.apitests.tests.claims;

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

import static com.frontline.apitests.utils.Fixtures.cancelClaim;
import static com.frontline.apitests.utils.Fixtures.claimedCount;
import static com.frontline.apitests.utils.Fixtures.createClaim;
import static com.frontline.apitests.utils.Fixtures.createEvent;
import static com.frontline.apitests.utils.Fixtures.createTicketType;
import static com.frontline.apitests.utils.TestData.claimBody;
import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.apache.http.HttpStatus.SC_NOT_FOUND;
import static org.apache.http.HttpStatus.SC_OK;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

@Feature("Claims")
class CancelClaimTest extends BaseApiTest {

    private static final String CANCELLED = "CANCELLED";

    @Test
    @TmsLink("TC-CLM-17")
    @Story("Cancel a claim")
    @DisplayName("POST /api/claims/{claimId}/cancellation cancels the claim and frees its tickets")
    void cancelsClaim() {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);
        long claimId = createClaim(eventId, claimBody(ticketTypeId));

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().post(ApiPaths.CANCELLATION, claimId);

        // then
        response.then().statusCode(SC_OK)
                .body(matchesJsonSchemaInClasspath(Schemas.CLAIM))
                .body("id", equalTo((int) claimId))
                .body("status", equalTo(CANCELLED))
                .body("cancelledAt", notNullValue());
        assertThat(claimedCount(eventId, ticketTypeId), equalTo(0));
    }

    @Test
    @TmsLink("TC-CLM-18")
    @Story("Cancel a claim")
    @DisplayName("POST /api/claims/{claimId}/cancellation sent twice changes nothing the second time")
    void cancellingTwiceChangesNothing() {
        // given
        long eventId = createEvent();
        long ticketTypeId = createTicketType(eventId);
        long claimId = createClaim(eventId, claimBody(ticketTypeId));
        String firstCancelledAt = cancelClaim(claimId);

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().post(ApiPaths.CANCELLATION, claimId);

        // then
        response.then().statusCode(SC_OK)
                .body("status", equalTo(CANCELLED))
                .body("cancelledAt", equalTo(firstCancelledAt));
        assertThat(claimedCount(eventId, ticketTypeId), equalTo(0));
    }

    @Test
    @TmsLink("TC-CLM-19")
    @Story("Cancel a claim")
    @DisplayName("POST /api/claims/{claimId}/cancellation answers 404 for an unknown claim")
    void cancellingUnknownClaimIsNotFound() {
        // given
        long eventId = createEvent();
        long newestClaimId = createClaim(eventId, claimBody(createTicketType(eventId)));

        // when
        Response response = given().spec(RequestSpecs.api())
                .when().post(ApiPaths.CANCELLATION, newestClaimId + 1);

        // then
        response.then().statusCode(SC_NOT_FOUND)
                .body(matchesJsonSchemaInClasspath(Schemas.ERROR));
    }
}
