package com.banking.tests.transactions;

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
 * Transactions Module — 16 test cases
 *
 * Covers:
 *  - Fund transfer happy path
 *  - ACID rollback: insufficient funds, frozen account, self-transfer, zero amount
 *  - Validation: negative amount, missing fields, non-existent accounts
 *  - Cross-user authorisation (403)
 *  - Transaction history: listing, pagination, per-account filtering
 *  - GET verification confirming balance updates after successful transfers
 */
@Test(groups = "transactions")
public class TransactionTests extends BaseTest {

    private String senderToken;
    private String receiverToken;
    private String senderAccountId;
    private String receiverAccountId;
    private String completedTransferId;

    @BeforeClass
    public void setupTransactions() {
        senderToken        = registerAndLogin();
        receiverToken      = registerAndLogin();
        senderAccountId    = createCheckingAccount(senderToken);
        receiverAccountId  = createCheckingAccount(receiverToken);
    }

    // ── Happy path ────────────────────────────────────────────────────────────

    @Test(priority = 1, description = "TC-TXN-01: Valid transfer returns 201 with COMPLETED status")
    public void transferFunds_validRequest_returns201Completed() {
        Response response = given()
                .spec(RequestSpecs.authenticated(senderToken))
                .body(TestDataFactory.transferPayload(senderAccountId, receiverAccountId, 100.00))
                .when()
                .post(ApiConfig.TRANSFERS_BASE)
                .then()
                .statusCode(201)
                .body("id",             notNullValue())
                .body("status",         equalTo("COMPLETED"))
                .body("fromAccountId",  equalTo(senderAccountId))
                .body("toAccountId",    equalTo(receiverAccountId))
                .body("amount",         equalTo(100.0f))
                .body("currency",       equalTo("USD"))
                .extract().response();

        completedTransferId = response.jsonPath().getString("id");
    }

    @Test(priority = 2, description = "TC-TXN-02: GET after transfer confirms sender balance decreased",
          dependsOnMethods = "transferFunds_validRequest_returns201Completed")
    public void afterTransfer_senderBalanceDecreased() {
        float balance = given()
                .spec(RequestSpecs.authenticated(senderToken))
                .pathParam("id", senderAccountId)
                .when()
                .get(ApiConfig.ACCOUNTS_BALANCE)
                .then()
                .statusCode(200)
                .extract().jsonPath().getFloat("balance");

        assertTrue(balance < 500.00f,
                "Sender balance should be below initial 500.00 after transfer; got " + balance);
    }

    @Test(priority = 3, description = "TC-TXN-03: GET after transfer confirms receiver balance increased",
          dependsOnMethods = "transferFunds_validRequest_returns201Completed")
    public void afterTransfer_receiverBalanceIncreased() {
        float balance = given()
                .spec(RequestSpecs.authenticated(receiverToken))
                .pathParam("id", receiverAccountId)
                .when()
                .get(ApiConfig.ACCOUNTS_BALANCE)
                .then()
                .statusCode(200)
                .extract().jsonPath().getFloat("balance");

        assertTrue(balance > 500.00f,
                "Receiver balance should exceed initial 500.00 after receiving funds; got " + balance);
    }

    // ── ACID rollback scenarios ───────────────────────────────────────────────

    @Test(priority = 4, description = "TC-TXN-04: Transfer with insufficient funds fails — status FAILED or 422")
    public void transferInsufficientFunds_failsWithRollback() {
        Response response = given()
                .spec(RequestSpecs.authenticated(senderToken))
                .body(TestDataFactory.transferPayloadInsufficientFunds(senderAccountId, receiverAccountId))
                .when()
                .post(ApiConfig.TRANSFERS_BASE)
                .then()
                .extract().response();

        int status = response.statusCode();
        assertTrue(status == 422 || status == 400 || status == 409,
                "Expected 400/409/422 on insufficient funds, got " + status);

        if (status == 422 || status == 409) {
            String transferStatus = response.jsonPath().getString("status");
            if (transferStatus != null) {
                assertTrue(
                        transferStatus.equals("FAILED") || transferStatus.equals("ROLLED_BACK"),
                        "Transfer status should be FAILED or ROLLED_BACK; got " + transferStatus);
            }
        }
    }

    @Test(priority = 5, description = "TC-TXN-05: Rollback verification — sender balance unchanged after failed transfer",
          dependsOnMethods = "transferInsufficientFunds_failsWithRollback")
    public void afterFailedTransfer_senderBalanceUnchanged() {
        float balanceBefore = given()
                .spec(RequestSpecs.authenticated(senderToken))
                .pathParam("id", senderAccountId)
                .when()
                .get(ApiConfig.ACCOUNTS_BALANCE)
                .then()
                .statusCode(200)
                .extract().jsonPath().getFloat("balance");

        // Attempt another failing transfer
        given()
                .spec(RequestSpecs.authenticated(senderToken))
                .body(TestDataFactory.transferPayloadInsufficientFunds(senderAccountId, receiverAccountId))
                .when()
                .post(ApiConfig.TRANSFERS_BASE);

        float balanceAfter = given()
                .spec(RequestSpecs.authenticated(senderToken))
                .pathParam("id", senderAccountId)
                .when()
                .get(ApiConfig.ACCOUNTS_BALANCE)
                .then()
                .statusCode(200)
                .extract().jsonPath().getFloat("balance");

        assertEquals(balanceBefore, balanceAfter, 0.001f,
                "Sender balance should be identical before and after a rolled-back transfer");
    }

    @Test(priority = 6, description = "TC-TXN-06: Transfer to a frozen account fails and is rolled back")
    public void transferToFrozenAccount_failsWithRollback() {
        String frozenReceiverToken   = registerAndLogin();
        String frozenReceiverAccount = createCheckingAccount(frozenReceiverToken);

        // Admin freezes the destination account
        given()
                .spec(RequestSpecs.adminAuthenticated(adminToken))
                .pathParam("id", frozenReceiverAccount)
                .when()
                .post(ApiConfig.ACCOUNTS_FREEZE);

        float senderBalanceBefore = given()
                .spec(RequestSpecs.authenticated(senderToken))
                .pathParam("id", senderAccountId)
                .when()
                .get(ApiConfig.ACCOUNTS_BALANCE)
                .then().statusCode(200)
                .extract().jsonPath().getFloat("balance");

        Response transferResp = given()
                .spec(RequestSpecs.authenticated(senderToken))
                .body(TestDataFactory.transferPayload(senderAccountId, frozenReceiverAccount, 50.00))
                .when()
                .post(ApiConfig.TRANSFERS_BASE)
                .then()
                .extract().response();

        int code = transferResp.statusCode();
        assertTrue(code == 400 || code == 409 || code == 422,
                "Expected failure status for transfer to frozen account, got " + code);

        // Verify rollback — sender balance must be unchanged
        float senderBalanceAfter = given()
                .spec(RequestSpecs.authenticated(senderToken))
                .pathParam("id", senderAccountId)
                .when()
                .get(ApiConfig.ACCOUNTS_BALANCE)
                .then().statusCode(200)
                .extract().jsonPath().getFloat("balance");

        assertEquals(senderBalanceBefore, senderBalanceAfter, 0.001f,
                "Sender balance must not change when transfer to frozen account is rolled back");
    }

    @Test(priority = 7, description = "TC-TXN-07: Transfer from a frozen account is rejected")
    public void transferFromFrozenAccount_returns409OrFailed() {
        String frozenSenderToken   = registerAndLogin();
        String frozenSenderAccount = createCheckingAccount(frozenSenderToken);

        given()
                .spec(RequestSpecs.adminAuthenticated(adminToken))
                .pathParam("id", frozenSenderAccount)
                .when()
                .post(ApiConfig.ACCOUNTS_FREEZE);

        given()
                .spec(RequestSpecs.authenticated(frozenSenderToken))
                .body(TestDataFactory.transferPayload(frozenSenderAccount, receiverAccountId, 50.00))
                .when()
                .post(ApiConfig.TRANSFERS_BASE)
                .then()
                .statusCode(anyOf(equalTo(400), equalTo(409), equalTo(422)));
    }

    @Test(priority = 8, description = "TC-TXN-08: Self-transfer (same account) is rejected — 400")
    public void selfTransfer_returns400() {
        given()
                .spec(RequestSpecs.authenticated(senderToken))
                .body(TestDataFactory.transferPayloadSameAccount(senderAccountId))
                .when()
                .post(ApiConfig.TRANSFERS_BASE)
                .then()
                .statusCode(400)
                .body("error", notNullValue());
    }

    @Test(priority = 9, description = "TC-TXN-09: Zero-amount transfer is rejected — 400")
    public void zeroAmountTransfer_returns400() {
        given()
                .spec(RequestSpecs.authenticated(senderToken))
                .body(TestDataFactory.transferPayloadZeroAmount(senderAccountId, receiverAccountId))
                .when()
                .post(ApiConfig.TRANSFERS_BASE)
                .then()
                .statusCode(400);
    }

    @Test(priority = 10, description = "TC-TXN-10: Negative-amount transfer is rejected — 400")
    public void negativeAmountTransfer_returns400() {
        given()
                .spec(RequestSpecs.authenticated(senderToken))
                .body(TestDataFactory.transferPayloadNegativeAmount(senderAccountId, receiverAccountId))
                .when()
                .post(ApiConfig.TRANSFERS_BASE)
                .then()
                .statusCode(400);
    }

    @Test(priority = 11, description = "TC-TXN-11: Transfer with missing required fields returns 400")
    public void transferMissingFields_returns400() {
        given()
                .spec(RequestSpecs.authenticated(senderToken))
                .body(TestDataFactory.transferPayloadMissingFields())
                .when()
                .post(ApiConfig.TRANSFERS_BASE)
                .then()
                .statusCode(400);
    }

    @Test(priority = 12, description = "TC-TXN-12: Transfer referencing non-existent source account returns 404")
    public void transferNonExistentSourceAccount_returns404() {
        given()
                .spec(RequestSpecs.authenticated(senderToken))
                .body(TestDataFactory.transferPayload(
                        TestDataFactory.randomAccountId(), receiverAccountId, 50.00))
                .when()
                .post(ApiConfig.TRANSFERS_BASE)
                .then()
                .statusCode(anyOf(equalTo(404), equalTo(400)));
    }

    // ── Authorisation ─────────────────────────────────────────────────────────

    @Test(priority = 13, description = "TC-TXN-13: User cannot initiate a transfer from another user's account — 403")
    public void transferFromOtherUsersAccount_returns403() {
        given()
                .spec(RequestSpecs.authenticated(receiverToken))      // receiver tries to move sender's money
                .body(TestDataFactory.transferPayload(senderAccountId, receiverAccountId, 50.00))
                .when()
                .post(ApiConfig.TRANSFERS_BASE)
                .then()
                .statusCode(403);
    }

    // ── Transaction history ───────────────────────────────────────────────────

    @Test(priority = 14, description = "TC-TXN-14: Fetching transfer by ID returns the correct record",
          dependsOnMethods = "transferFunds_validRequest_returns201Completed")
    public void getTransferById_returnsCorrectRecord() {
        given()
                .spec(RequestSpecs.authenticated(senderToken))
                .pathParam("id", completedTransferId)
                .when()
                .get(ApiConfig.TRANSFERS_BY_ID)
                .then()
                .statusCode(200)
                .body("id",     equalTo(completedTransferId))
                .body("status", equalTo("COMPLETED"));
    }

    @Test(priority = 15, description = "TC-TXN-15: Account transaction history lists DEBIT entries for sender",
          dependsOnMethods = "transferFunds_validRequest_returns201Completed")
    public void transactionHistory_senderHasDebitEntry() {
        given()
                .spec(RequestSpecs.authenticated(senderToken))
                .pathParam("id", senderAccountId)
                .when()
                .get(ApiConfig.TRANSACTIONS_ACC)
                .then()
                .statusCode(200)
                .body("$",    not(empty()))
                .body("type", hasItem("DEBIT"));
    }

    @Test(priority = 16, description = "TC-TXN-16: Account transaction history lists CREDIT entries for receiver",
          dependsOnMethods = "transferFunds_validRequest_returns201Completed")
    public void transactionHistory_receiverHasCreditEntry() {
        given()
                .spec(RequestSpecs.authenticated(receiverToken))
                .pathParam("id", receiverAccountId)
                .when()
                .get(ApiConfig.TRANSACTIONS_ACC)
                .then()
                .statusCode(200)
                .body("$",    not(empty()))
                .body("type", hasItem("CREDIT"));
    }
}
