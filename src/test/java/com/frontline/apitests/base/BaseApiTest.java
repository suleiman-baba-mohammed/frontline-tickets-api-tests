package com.frontline.apitests.base;

import io.qameta.allure.Epic;
import io.restassured.RestAssured;
import org.junit.jupiter.api.BeforeAll;

/** Shared set-up for every test class. */
@Epic("Frontline Tickets API")
public abstract class BaseApiTest {

    @BeforeAll
    static void logOnlyFailures() {
        // A passing test prints nothing; a failing one prints its request and response.
        RestAssured.enableLoggingOfRequestAndResponseIfValidationFails();
    }
}
