package com.frontline.apitests.specs;

import com.frontline.apitests.config.TestConfig;
import io.qameta.allure.restassured.AllureRestAssured;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;

/** The settings every request shares, kept in one place. */
public final class RequestSpecs {

    private RequestSpecs() {
    }

    /** A JSON request to the API under test, attached to the Allure report with its response. */
    public static RequestSpecification api() {
        return new RequestSpecBuilder()
                .setBaseUri(TestConfig.baseUri())
                .setContentType(ContentType.JSON)
                .setAccept(ContentType.JSON)
                .addFilter(new AllureRestAssured())
                .build();
    }
}
