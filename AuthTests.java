package com.banking.tests.auth;

import com.banking.base.BaseTest;
import com.banking.config.ApiConfig;
import com.banking.specs.RequestSpecs;
import com.banking.utils.TestDataFactory;
import io.restassured.response.Response;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.testng.Assert.*;

/**
 * Auth Module — 14 test cases
 *
 * Covers:
 *  - User registration (happy path + validation errors)
 *  - Login (valid credentials, wrong password, unknown user, blank fields)
 *  - JWT structure assertions
 *  - Token refresh
 *  - Logout
 *  - Accessing protected endpoints without / with a malformed token (401)
 */
@Test(groups = "auth")
public class AuthTests extends BaseTest {

    private Map<String, Object> registeredUser;
    private String              userAccessToken;
    private String              userRefreshToken;

    @BeforeClass
    public void setupAuth() {
        registeredUser  = TestDataFactory.validRegisterPayload();
        userAccessToken = null;
    }

    // ── Registration ──────────────────────────────────────────────────────────

    @Test(priority = 1, description = "TC-AUTH-01: Successful user registration returns 201 with user details")
    public void registerNewUser_returns201() {
        given()
                .spec(RequestSpecs.unauthenticated())
                .body(registeredUser)
                .when()
                .post(ApiConfig.AUTH_REGISTER)
                .then()
                .statusCode(201)
                .body("id",        notNullValue())
                .body("username",  equalTo(registeredUser.get("username")))
                .body("email",     equalTo(registeredUser.get("email")))
                .body("password",  nullValue());           // password must never be returned
    }

    @Test(priority = 2, description = "TC-AUTH-02: Duplicate username registration returns 409 Conflict")
    public void registerDuplicateUsername_returns409() {
        given()
                .spec(RequestSpecs.unauthenticated())
                .body(registeredUser)
                .when()
                .post(ApiConfig.AUTH_REGISTER)
                .then()
                .statusCode(409)
                .body("error", containsStringIgnoringCase("already exists"));
    }

    @Test(priority = 3, description = "TC-AUTH-03: Registration with missing required fields returns 400")
    public void registerMissingFields_returns400() {
        Map<String, Object> incomplete = Map.of("username", "partial_user");

        given()
                .spec(RequestSpecs.unauthenticated())
                .body(incomplete)
                .when()
                .post(ApiConfig.AUTH_REGISTER)
                .then()
                .statusCode(400)
                .body("error",  notNullValue());
    }

    @Test(priority = 4, description = "TC-AUTH-04: Registration with a weak password returns 400")
    public void registerWeakPassword_returns400() {
        Map<String, Object> weakPass = TestDataFactory.validRegisterPayload();
        weakPass.put("password", "123");

        given()
                .spec(RequestSpecs.unauthenticated())
                .body(weakPass)
                .when()
                .post(ApiConfig.AUTH_REGISTER)
                .then()
                .statusCode(400)
                .body("message", containsStringIgnoringCase("password"));
    }

    // ── Login ─────────────────────────────────────────────────────────────────

    @Test(priority = 5, description = "TC-AUTH-05: Valid credentials return 200 with JWT tokens")
    public void loginWithValidCredentials_returns200AndToken() {
        Response response = given()
                .spec(RequestSpecs.unauthenticated())
                .body(TestDataFactory.loginPayload(
                        (String) registeredUser.get("username"),
                        (String) registeredUser.get("password")))
                .when()
                .post(ApiConfig.AUTH_LOGIN)
                .then()
                .statusCode(200)
                .body("accessToken",  notNullValue())
                .body("refreshToken", notNullValue())
                .body("tokenType",    equalToIgnoringCase("bearer"))
                .body("expiresIn",    greaterThan(0))
                .extract().response();

        userAccessToken  = response.jsonPath().getString("accessToken");
        userRefreshToken = response.jsonPath().getString("refreshToken");
        assertNotNull(userAccessToken,  "accessToken should not be null");
        assertNotNull(userRefreshToken, "refreshToken should not be null");
    }

    @Test(priority = 6, description = "TC-AUTH-06: Wrong password returns 401 Unauthorized")
    public void loginWithWrongPassword_returns401() {
        given()
                .spec(RequestSpecs.unauthenticated())
                .body(TestDataFactory.loginPayload(
                        (String) registeredUser.get("username"), "WrongPassword!999"))
                .when()
                .post(ApiConfig.AUTH_LOGIN)
                .then()
                .statusCode(401)
                .body("error", notNullValue());
    }

    @Test(priority = 7, description = "TC-AUTH-07: Non-existent user returns 401")
    public void loginNonExistentUser_returns401() {
        given()
                .spec(RequestSpecs.unauthenticated())
                .body(TestDataFactory.invalidLoginPayload())
                .when()
                .post(ApiConfig.AUTH_LOGIN)
                .then()
                .statusCode(401);
    }

    @Test(priority = 8, description = "TC-AUTH-08: Blank username and password return 400")
    public void loginBlankCredentials_returns400() {
        given()
                .spec(RequestSpecs.unauthenticated())
                .body(TestDataFactory.blankLoginPayload())
                .when()
                .post(ApiConfig.AUTH_LOGIN)
                .then()
                .statusCode(400);
    }

    // ── JWT / Bearer token validation ─────────────────────────────────────────

    @Test(priority = 9, description = "TC-AUTH-09: Request without Authorization header returns 401",
          dependsOnMethods = "loginWithValidCredentials_returns200AndToken")
    public void accessProtectedEndpointWithoutToken_returns401() {
        given()
                .spec(RequestSpecs.unauthenticated())
                .when()
                .get(ApiConfig.ACCOUNTS_BASE)
                .then()
                .statusCode(401);
    }

    @Test(priority = 10, description = "TC-AUTH-10: Malformed Bearer token returns 401",
          dependsOnMethods = "loginWithValidCredentials_returns200AndToken")
    public void accessProtectedEndpointWithMalformedToken_returns401() {
        given()
                .spec(RequestSpecs.unauthenticated())
                .header("Authorization", "Bearer this.is.not.a.valid.jwt")
                .when()
                .get(ApiConfig.ACCOUNTS_BASE)
                .then()
                .statusCode(401);
    }

    @Test(priority = 11, description = "TC-AUTH-11: Expired token (crafted) returns 401")
    public void accessProtectedEndpointWithExpiredToken_returns401() {
        // Simulate an expired token (static value known to be expired)
        String expiredToken = "eyJhbGciOiJIUzI1NiJ9"
                + ".eyJzdWIiOiJ1c2VyQGJhbmsuZGV2IiwiaWF0IjoxNjAwMDAwMDAwLCJleHAiOjE2MDAwMDAwMDF9"
                + ".SflKxwRJSMeKKF2QT4fwpMeJf36POk6yJV_adQssw5c";

        given()
                .spec(RequestSpecs.unauthenticated())
                .header("Authorization", "Bearer " + expiredToken)
                .when()
                .get(ApiConfig.ACCOUNTS_BASE)
                .then()
                .statusCode(401);
    }

    @Test(priority = 12, description = "TC-AUTH-12: Regular user cannot access admin-only endpoint — 403",
          dependsOnMethods = "loginWithValidCredentials_returns200AndToken")
    public void regularUserAccessAdminEndpoint_returns403() {
        given()
                .spec(RequestSpecs.authenticated(userAccessToken))
                .when()
                .get(ApiConfig.API_V1 + "/admin/users")
                .then()
                .statusCode(403);
    }

    // ── Token refresh ─────────────────────────────────────────────────────────

    @Test(priority = 13, description = "TC-AUTH-13: Valid refresh token issues a new access token",
          dependsOnMethods = "loginWithValidCredentials_returns200AndToken")
    public void refreshWithValidToken_returnsNewAccessToken() {
        given()
                .spec(RequestSpecs.unauthenticated())
                .body(Map.of("refreshToken", userRefreshToken))
                .when()
                .post(ApiConfig.AUTH_REFRESH)
                .then()
                .statusCode(200)
                .body("accessToken", notNullValue());
    }

    // ── Logout ────────────────────────────────────────────────────────────────

    @Test(priority = 14, description = "TC-AUTH-14: Logout invalidates the token — subsequent calls return 401",
          dependsOnMethods = "loginWithValidCredentials_returns200AndToken")
    public void logout_invalidatesToken() {
        // Obtain a disposable token
        String disposableToken = registerAndLogin();

        given()
                .spec(RequestSpecs.authenticated(disposableToken))
                .when()
                .post(ApiConfig.AUTH_LOGOUT)
                .then()
                .statusCode(200);

        // Token must no longer be accepted
        given()
                .spec(RequestSpecs.authenticated(disposableToken))
                .when()
                .get(ApiConfig.ACCOUNTS_BASE)
                .then()
                .statusCode(401);
    }
}
