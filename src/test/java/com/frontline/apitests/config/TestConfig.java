package com.frontline.apitests.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;

/**
 * Where the API under test runs. {@code -Dapi.baseUri=...} wins; otherwise the value in
 * {@code config/dev.properties} is used, so the tests also run from the IDE.
 */
public final class TestConfig {

    private static final String BASE_URI_KEY = "api.baseUri";
    private static final String DEFAULTS_FILE = "/config/dev.properties";

    private TestConfig() {
    }

    public static String baseUri() {
        String fromCommandLine = System.getProperty(BASE_URI_KEY);
        if (fromCommandLine != null && !fromCommandLine.isBlank()) {
            return fromCommandLine;
        }
        return defaults().getProperty(BASE_URI_KEY);
    }

    private static Properties defaults() {
        try (InputStream in = TestConfig.class.getResourceAsStream(DEFAULTS_FILE)) {
            if (in == null) {
                throw new IllegalStateException(DEFAULTS_FILE + " is missing from the test resources");
            }
            Properties properties = new Properties();
            properties.load(in);
            return properties;
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + DEFAULTS_FILE, e);
        }
    }
}
