package com.banking.specs;

import com.banking.config.ApiConfig;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.filter.log.LogDetail;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;

/**
 * Shared Rest Assured {@link RequestSpecification} factories.
 *
 * <p>All test classes obtain specs from here so the base URI, content-type,
 * timeouts, and logging config are defined in exactly one place.
 */
public final class RequestSpecs {

    private RequestSpecs() {}

    /**
     * Unauthenticated spec — used for login, registration, and
     * any endpoint that should be publicly accessible.
     */
    public static RequestSpecification unauthenticated() {
        return new RequestSpecBuilder()
                .setBaseUri(ApiConfig.BASE_URL)
                .setContentType(ContentType.JSON)
                .setAccept(ContentType.JSON)
                .setConfig(io.restassured.RestAssured.config()
                        .connectionConfig(io.restassured.config.ConnectionConfig.connectionConfig()
                                .closeIdleConnectionsAfterEachResponse())
                        .httpClient(io.restassured.config.HttpClientConfig.httpClientConfig()
                                .setParam("http.connection.timeout", ApiConfig.CONNECTION_TIMEOUT)
                                .setParam("http.socket.timeout",     ApiConfig.READ_TIMEOUT)))
                .log(LogDetail.METHOD)
                .log(LogDetail.URI)
                .build();
    }

    /**
     * Authenticated spec — attaches a Bearer JWT so individual tests
     * never have to handle the Authorization header manually.
     *
     * @param token raw JWT string (without "Bearer " prefix)
     */
    public static RequestSpecification authenticated(String token) {
        return new RequestSpecBuilder()
                .addRequestSpecification(unauthenticated())
                .addHeader("Authorization", "Bearer " + token)
                .build();
    }

    /**
     * Admin-privileged spec — same as {@link #authenticated(String)} but
     * semantically labelled for tests that exercise admin-only endpoints.
     *
     * @param adminToken JWT belonging to an ADMIN-role user
     */
    public static RequestSpecification adminAuthenticated(String adminToken) {
        return authenticated(adminToken);
    }
}
