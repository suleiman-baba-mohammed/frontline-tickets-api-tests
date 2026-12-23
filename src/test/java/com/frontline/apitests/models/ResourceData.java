package com.frontline.apitests.models;

import java.util.List;
import java.util.Map;

/**
 * The test data for one kind of request body, as stored in a file such as
 * {@code testdata/events.json}.
 *
 * @param valid     a body the API accepts
 * @param updated   a different valid body, used to test updates
 * @param invalid   bodies the API must refuse with 400
 * @param accepted  bodies at the edge of the rules that the API must still accept
 * @param different valid bodies that are not the same request as {@code valid}
 */
public record ResourceData(Map<String, Object> valid, Map<String, Object> updated,
                           List<BodyCase> invalid, List<BodyCase> accepted,
                           List<BodyCase> different) {

    public ResourceData {
        updated = updated == null ? Map.of() : updated;
        invalid = invalid == null ? List.of() : invalid;
        accepted = accepted == null ? List.of() : accepted;
        different = different == null ? List.of() : different;
    }
}
