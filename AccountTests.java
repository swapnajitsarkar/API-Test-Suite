package com.banking.tests.accounts;

import com.banking.base.BaseTest;
import com.banking.config.ApiConfig;
import com.banking.specs.RequestSpecs;
import com.banking.utils.TestDataFactory;
import io.restassured.response.Response;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.testng.Assert.*;

/**
 * Accounts Module — 15 test cases
 *
 * Covers:
 *  - Account creation (happy path, validation errors)
 *  - Fetching own vs. another user's account (401 / 403)
 *  - Balance retrieval
 *  - Account freeze / unfreeze (admin-only)
 *  - Listing accounts
 *  - Soft-delete / close account
 */
@Test(groups = "accounts")
public class AccountTests extends BaseTest {

    private String userToken;
    private String otherUserToken;
    private String createdAccountId;
    private String otherAccountId;

    @BeforeClass
    public void setupAccounts() {
        userToken      = registerAndLogin();
        otherUserToken = registerAndLogin();
    }

    // ── Create account ────────────────────────────────────────────────────────

    @Test(priority = 1, description = "TC-ACC-01: Authenticated user can create a CHECKING account — 201")
    public void createCheckingAccount_returns201() {
        Response response = given()
                .spec(RequestSpecs.authenticated(userToken))
                .body(TestDataFactory.checkingAccountPayload())
                .when()
                .post(ApiConfig.ACCOUNTS_BASE)
                .then()
                .statusCode(201)
                .body("id",          notNullValue())
                .body("accountType", equalTo("CHECKING"))
                .body("currency",    equalTo("USD"))
                .body("balance",     equalTo(500.0f))
                .body("status",      equalTo("ACTIVE"))
                .extract().response();

        createdAccountId = response.jsonPath().getString("id");
        assertNotNull(createdAccountId, "Account ID must be present in the response");
    }

    @Test(priority = 2, description = "TC-ACC-02: Authenticated user can create a SAVINGS account — 201")
    public void createSavingsAccount_returns201() {
        given()
                .spec(RequestSpecs.authenticated(userToken))
                .body(TestDataFactory.savingsAccountPayload())
                .when()
                .post(ApiConfig.ACCOUNTS_BASE)
                .then()
                .statusCode(201)
                .body("accountType", equalTo("SAVINGS"))
                .body("balance",     equalTo(1000.0f));
    }

    @Test(priority = 3, description = "TC-ACC-03: Unauthenticated request to create account returns 401")
    public void createAccount_withoutToken_returns401() {
        given()
                .spec(RequestSpecs.unauthenticated())
                .body(TestDataFactory.checkingAccountPayload())
                .when()
                .post(ApiConfig.ACCOUNTS_BASE)
                .then()
                .statusCode(401);
    }

    @Test(priority = 4, description = "TC-ACC-04: Missing accountType field returns 400")
    public void createAccount_missingType_returns400() {
        given()
                .spec(RequestSpecs.authenticated(userToken))
                .body(TestDataFactory.accountPayloadMissingType())
                .when()
                .post(ApiConfig.ACCOUNTS_BASE)
                .then()
                .statusCode(400)
                .body("error", notNullValue());
    }

    @Test(priority = 5, description = "TC-ACC-05: Invalid accountType value returns 400")
    public void createAccount_invalidType_returns400() {
        given()
                .spec(RequestSpecs.authenticated(userToken))
                .body(TestDataFactory.accountPayloadInvalidType())
                .when()
                .post(ApiConfig.ACCOUNTS_BASE)
                .then()
                .statusCode(400);
    }

    @Test(priority = 6, description = "TC-ACC-06: Negative initial deposit returns 400")
    public void createAccount_negativeDeposit_returns400() {
        given()
                .spec(RequestSpecs.authenticated(userToken))
                .body(TestDataFactory.accountPayloadNegativeDeposit())
                .when()
                .post(ApiConfig.ACCOUNTS_BASE)
                .then()
                .statusCode(400)
                .body("message", containsStringIgnoringCase("deposit"));
    }

    // ── Fetch account ─────────────────────────────────────────────────────────

    @Test(priority = 7, description = "TC-ACC-07: Owner can fetch their own account by ID — 200",
          dependsOnMethods = "createCheckingAccount_returns201")
    public void getAccountById_owner_returns200() {
        given()
                .spec(RequestSpecs.authenticated(userToken))
                .pathParam("id", createdAccountId)
                .when()
                .get(ApiConfig.ACCOUNTS_BY_ID)
                .then()
                .statusCode(200)
                .body("id",     equalTo(createdAccountId))
                .body("status", equalTo("ACTIVE"));
    }

    @Test(priority = 8, description = "TC-ACC-08: Another user cannot fetch someone else's account — 403",
          dependsOnMethods = "createCheckingAccount_returns201")
    public void getAccountById_differentOwner_returns403() {
        given()
                .spec(RequestSpecs.authenticated(otherUserToken))
                .pathParam("id", createdAccountId)
                .when()
                .get(ApiConfig.ACCOUNTS_BY_ID)
                .then()
                .statusCode(403);
    }

    @Test(priority = 9, description = "TC-ACC-09: Non-existent account ID returns 404")
    public void getAccountById_nonExistent_returns404() {
        given()
                .spec(RequestSpecs.authenticated(userToken))
                .pathParam("id", TestDataFactory.randomAccountId())
                .when()
                .get(ApiConfig.ACCOUNTS_BY_ID)
                .then()
                .statusCode(404)
                .body("error", notNullValue());
    }

    // ── List accounts ─────────────────────────────────────────────────────────

    @Test(priority = 10, description = "TC-ACC-10: Listing own accounts returns only the authenticated user's accounts")
    public void listAccounts_returnsOnlyOwnAccounts() {
        // Other user creates their account so there's data for both parties
        otherAccountId = createCheckingAccount(otherUserToken);

        given()
                .spec(RequestSpecs.authenticated(userToken))
                .when()
                .get(ApiConfig.ACCOUNTS_BASE)
                .then()
                .statusCode(200)
                .body("$",              not(empty()))
                .body("id",            not(hasItem(otherAccountId)));
    }

    // ── Balance ───────────────────────────────────────────────────────────────

    @Test(priority = 11, description = "TC-ACC-11: Balance endpoint returns current balance",
          dependsOnMethods = "createCheckingAccount_returns201")
    public void getBalance_returns200WithBalance() {
        given()
                .spec(RequestSpecs.authenticated(userToken))
                .pathParam("id", createdAccountId)
                .when()
                .get(ApiConfig.ACCOUNTS_BALANCE)
                .then()
                .statusCode(200)
                .body("balance",  notNullValue())
                .body("currency", equalTo("USD"));
    }

    // ── Freeze / Unfreeze (admin-only) ────────────────────────────────────────

    @Test(priority = 12, description = "TC-ACC-12: Admin can freeze an account — status becomes FROZEN",
          dependsOnMethods = "createCheckingAccount_returns201")
    public void adminFreezeAccount_returns200AndStatusFrozen() {
        given()
                .spec(RequestSpecs.adminAuthenticated(adminToken))
                .pathParam("id", createdAccountId)
                .when()
                .post(ApiConfig.ACCOUNTS_FREEZE)
                .then()
                .statusCode(200)
                .body("status", equalTo("FROZEN"));
    }

    @Test(priority = 13, description = "TC-ACC-13: Regular user cannot freeze an account — 403",
          dependsOnMethods = "createCheckingAccount_returns201")
    public void regularUserFreezeAccount_returns403() {
        given()
                .spec(RequestSpecs.authenticated(userToken))
                .pathParam("id", createdAccountId)
                .when()
                .post(ApiConfig.ACCOUNTS_FREEZE)
                .then()
                .statusCode(403);
    }

    @Test(priority = 14, description = "TC-ACC-14: Admin can unfreeze a previously frozen account",
          dependsOnMethods = "adminFreezeAccount_returns200AndStatusFrozen")
    public void adminUnfreezeAccount_returns200AndStatusActive() {
        given()
                .spec(RequestSpecs.adminAuthenticated(adminToken))
                .pathParam("id", createdAccountId)
                .when()
                .post(ApiConfig.ACCOUNTS_UNFREEZE)
                .then()
                .statusCode(200)
                .body("status", equalTo("ACTIVE"));
    }

    @Test(priority = 15, description = "TC-ACC-15: Closing (soft-deleting) an account returns 200 or 204",
          dependsOnMethods = "createCheckingAccount_returns201")
    public void closeAccount_returns200Or204() {
        // Create a throwaway account to close
        String throwawayId = createCheckingAccount(userToken);

        int statusCode = given()
                .spec(RequestSpecs.authenticated(userToken))
                .pathParam("id", throwawayId)
                .when()
                .delete(ApiConfig.ACCOUNTS_BY_ID)
                .then()
                .extract().statusCode();

        assertTrue(
                statusCode == 200 || statusCode == 204,
                "Expected 200 or 204 on account close, got " + statusCode);

        // Verify account is no longer fetchable (404) or shows CLOSED status
        Response fetchResp = given()
                .spec(RequestSpecs.authenticated(userToken))
                .pathParam("id", throwawayId)
                .when()
                .get(ApiConfig.ACCOUNTS_BY_ID)
                .then()
                .extract().response();

        boolean closedOrGone =
                fetchResp.statusCode() == 404 ||
                "CLOSED".equals(fetchResp.jsonPath().getString("status"));

        assertTrue(closedOrGone, "Account should be CLOSED or return 404 after deletion");
    }
}
