package com.frontline.apitests.models;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One request body to try, read from a test data file: the valid body with some fields
 * changed or left out.
 *
 * @param name    what the case tries, shown as the test's name
 * @param changes fields to set to another value
 * @param remove  fields to leave out
 * @param field   for an invalid case, the field the API must name in its 400 answer
 */
public record BodyCase(String name, Map<String, Object> changes, List<String> remove, String field) {

    public BodyCase {
        changes = changes == null ? Map.of() : changes;
        remove = remove == null ? List.of() : remove;
    }

    /** The valid body with this case's changes and removals applied. */
    public Map<String, Object> applyTo(Map<String, Object> validBody) {
        Map<String, Object> body = new HashMap<>(validBody);
        body.putAll(changes);
        remove.forEach(body::remove);
        return body;
    }

    @Override
    public String toString() {
        return name;
    }
}
