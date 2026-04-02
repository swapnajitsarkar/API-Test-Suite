package com.banking.base;

import com.banking.config.ApiConfig;
import com.banking.specs.RequestSpecs;
import com.banking.utils.TestDataFactory;
import io.restassured.RestAssured;
import io.restassured.response.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testng.annotations.BeforeSuite;

import java.util.Map;

import static io.restassured.RestAssured.given;

/**
 * Common base class for all test modules.
 *
 * <p>Responsibilities:
 * <ul>
 *   <li>Configure RestAssured defaults once per suite run.</li>
 *   <li>Provide helpers to obtain JWT tokens (user and admin) so individual
 *       tests don't duplicate login logic.</li>
 *   <li>Expose shared state (user token, admin token, seeded account IDs)
 *       that downstream tests can reference after @BeforeClass setup.</li>
 * </ul>
 */
public abstract class BaseTest {

    protected static final Logger log = LoggerFactory.getLogger(BaseTest.class);

    // ── Shared auth state (populated by subclass @BeforeClass) ────────────────
    protected static String userToken;
    protected static String adminToken;
    protected static String testUserId;

    // ── Seeded test account IDs ───────────────────────────────────────────────
    protected static String primaryAccountId;
    protected static String secondaryAccountId;

    @BeforeSuite(alwaysRun = true)
    public void configureSuite() {
        RestAssured.enableLoggingOfRequestAndResponseIfValidationFails();
        RestAssured.useRelaxedHTTPSValidation();
        log.info("Test suite initialised — base URL: {}", ApiConfig.BASE_URL);

        adminToken = obtainAdminToken();
        log.info("Admin token acquired");
    }

    // ─────────────────────────────────────────────────────────────────────────
    //  Token helpers
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Logs in with the seeded admin credentials and returns the access token.
     */
    protected static String obtainAdminToken() {
        Map<String, Object> body = TestDataFactory.loginPayload(
                ApiConfig.ADMIN_USERNAME, ApiConfig.ADMIN_PASSWORD);

        Response response = given()
                .spec(RequestSpecs.unauthenticated())
                .body(body)
                .when()
                .post(ApiConfig.AUTH_LOGIN);

        if (response.statusCode() != 200) {
            log.warn("Admin login returned {}; downstream tests requiring adminToken will fail.", response.statusCode());
            return "INVALID_ADMIN_TOKEN";
        }

        return response.jsonPath().getString("accessToken");
    }

    /**
     * Registers a fresh user, logs in, and returns the access token.
     * Callers receive a unique token per call — safe to use in parallel.
     */
    protected static String registerAndLogin() {
        Map<String, Object> regBody = TestDataFactory.validRegisterPayload();

        given()
                .spec(RequestSpecs.unauthenticated())
                .body(regBody)
                .when()
                .post(ApiConfig.AUTH_REGISTER)
                .then()
                .statusCode(201);

        Response loginResp = given()
                .spec(RequestSpecs.unauthenticated())
                .body(TestDataFactory.loginPayload(
                        (String) regBody.get("username"),
                        (String) regBody.get("password")))
                .when()
                .post(ApiConfig.AUTH_LOGIN);

        loginResp.then().statusCode(200);
        return loginResp.jsonPath().getString("accessToken");
    }

    /**
     * Creates a CHECKING account for the given token and returns its ID.
     */
    protected static String createCheckingAccount(String token) {
        return given()
                .spec(RequestSpecs.authenticated(token))
                .body(TestDataFactory.checkingAccountPayload())
                .when()
                .post(ApiConfig.ACCOUNTS_BASE)
                .then()
                .statusCode(201)
                .extract()
                .jsonPath()
                .getString("id");
    }

    /**
     * Creates a SAVINGS account for the given token and returns its ID.
     */
    protected static String createSavingsAccount(String token) {
        return given()
                .spec(RequestSpecs.authenticated(token))
                .body(TestDataFactory.savingsAccountPayload())
                .when()
                .post(ApiConfig.ACCOUNTS_BASE)
                .then()
                .statusCode(201)
                .extract()
                .jsonPath()
                .getString("id");
    }
}
