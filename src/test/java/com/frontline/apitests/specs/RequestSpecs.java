package com.frontline.apitests.specs;

import com.frontline.apitests.config.TestConfig;
import io.qameta.allure.restassured.AllureRestAssured;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.config.JsonConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.http.ContentType;
import io.restassured.path.json.config.JsonPathConfig.NumberReturnType;
import io.restassured.specification.RequestSpecification;

import java.util.Map;

/** The settings every request shares, kept in one place. */
public final class RequestSpecs {

    /** Read decimals such as prices as BigDecimal, so 150.00 is not rounded into a float. */
    private static final RestAssuredConfig EXACT_DECIMALS = RestAssuredConfig.config()
            .jsonConfig(JsonConfig.jsonConfig().numberReturnType(NumberReturnType.BIG_DECIMAL));

    private static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    private RequestSpecs() {
    }

    /** A JSON request to the API under test, attached to the Allure report with its response. */
    public static RequestSpecification api() {
        return new RequestSpecBuilder()
                .setBaseUri(TestConfig.baseUri())
                .setConfig(EXACT_DECIMALS)
                .setContentType(ContentType.JSON)
                .setAccept(ContentType.JSON)
                .addFilter(new AllureRestAssured())
                .build();
    }

    /** A claim request: the body, sent with this Idempotency-Key. */
    public static RequestSpecification claim(Map<String, Object> body, String idempotencyKey) {
        return api().header(IDEMPOTENCY_KEY, idempotencyKey).body(body);
    }
}
