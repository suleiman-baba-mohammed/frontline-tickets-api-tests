package com.frontline.apitests.utils;

/** The JSON Schema files in {@code src/test/resources/schemas}, one per response body. */
public final class Schemas {

    public static final String EVENT = "schemas/event.json";
    public static final String EVENT_LIST = "schemas/event-list.json";
    public static final String TICKET_TYPE = "schemas/ticket-type.json";
    public static final String TICKET_TYPE_LIST = "schemas/ticket-type-list.json";
    public static final String CLAIM = "schemas/claim.json";
    public static final String CLAIM_LIST = "schemas/claim-list.json";
    public static final String AVAILABILITY = "schemas/availability.json";
    public static final String ERROR = "schemas/error.json";

    private Schemas() {
    }
}
