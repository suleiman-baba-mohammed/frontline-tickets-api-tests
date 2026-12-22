package com.frontline.apitests.utils;

/** The API's paths, as listed in its OpenAPI description. */
public final class ApiPaths {

    public static final String EVENTS = "/api/events";
    public static final String EVENT = "/api/events/{id}";
    public static final String TICKET_TYPES = "/api/events/{eventId}/ticket-types";
    public static final String TICKET_TYPE = "/api/events/{eventId}/ticket-types/{id}";
    public static final String AVAILABILITY = "/api/events/{eventId}/ticket-types/{id}/availability";
    public static final String EVENT_CLAIMS = "/api/events/{eventId}/claims";
    public static final String CLAIMS = "/api/claims";
    public static final String CLAIM = "/api/claims/{claimId}";
    public static final String CANCELLATION = "/api/claims/{claimId}/cancellation";

    private ApiPaths() {
    }
}
