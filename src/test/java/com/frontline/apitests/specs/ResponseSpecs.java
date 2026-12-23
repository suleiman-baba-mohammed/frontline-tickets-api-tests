package com.frontline.apitests.specs;

import com.frontline.apitests.utils.Schemas;
import io.restassured.builder.ResponseSpecBuilder;
import io.restassured.specification.ResponseSpecification;

import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.equalTo;

/** What several responses have in common, kept in one place. */
public final class ResponseSpecs {

    private ResponseSpecs() {
    }

    /** The API's error shape, with the same status in the body as in the HTTP answer. */
    public static ResponseSpecification error(int status) {
        return new ResponseSpecBuilder()
                .expectStatusCode(status)
                .expectBody(matchesJsonSchemaInClasspath(Schemas.ERROR))
                .expectBody("status", equalTo(status))
                .build();
    }
}
