package com.frontline.apitests.utils;

import com.frontline.apitests.models.ResourceData;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The request data the tests send, read from {@code testdata/*.json} or made fresh for one test. */
public final class TestData {

    public static final ResourceData EVENTS =
            TestDataReader.fromJson("events.json", ResourceData.class);
    public static final ResourceData TICKET_TYPES =
            TestDataReader.fromJson("ticket-types.json", ResourceData.class);
    public static final ResourceData CLAIMS =
            TestDataReader.fromJson("claims.json", ResourceData.class);

    /** How many tickets the valid ticket type has. */
    public static final int CAPACITY = (Integer) TICKET_TYPES.valid().get("capacity");

    /** How many tickets the valid claim takes. */
    public static final int QUANTITY = (Integer) CLAIMS.valid().get("quantity");

    private TestData() {
    }

    /** The valid claim body, for this ticket type. */
    public static Map<String, Object> claimBody(long ticketTypeId) {
        Map<String, Object> body = new HashMap<>(CLAIMS.valid());
        body.put("ticketTypeId", ticketTypeId);
        return body;
    }

    /** A new key for each purchase, as a real client would generate. */
    public static String newKey() {
        return UUID.randomUUID().toString();
    }

    /** A new key padded to this many characters. */
    public static String newKey(int length) {
        String key = newKey();
        return key + "k".repeat(length - key.length());
    }

    /** A buyer name no other test uses, so a search by name finds only this test's claims. */
    public static String uniqueBuyerName() {
        return CLAIMS.valid().get("buyerName") + " " + UUID.randomUUID().toString().substring(0, 8);
    }

    /** A price as an exact number, so that 120 and 120.00 compare as the same price. */
    public static BigDecimal decimal(Object price) {
        return new BigDecimal(price.toString());
    }
}
