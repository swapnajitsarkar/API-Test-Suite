package com.banking.utils;

import com.github.javafaker.Faker;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Generates realistic, randomised test payloads so no two test runs use
 * identical data — avoids false passes caused by cached/stale state.
 */
public final class TestDataFactory {

    private static final Faker FAKER = new Faker();

    private TestDataFactory() {}

    // ── Auth payloads ─────────────────────────────────────────────────────────

    public static Map<String, Object> validRegisterPayload() {
        String firstName = FAKER.name().firstName();
        String lastName  = FAKER.name().lastName();
        Map<String, Object> payload = new HashMap<>();
        payload.put("firstName", firstName);
        payload.put("lastName",  lastName);
        payload.put("username",  (firstName + "." + lastName + UUID.randomUUID().toString().substring(0, 6)).toLowerCase());
        payload.put("password",  "Test@" + FAKER.number().digits(6) + "!");
        payload.put("email",     FAKER.internet().emailAddress());
        payload.put("phone",     FAKER.phoneNumber().subscriberNumber(10));
        return payload;
    }

    public static Map<String, Object> loginPayload(String username, String password) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("username", username);
        payload.put("password", password);
        return payload;
    }

    public static Map<String, Object> invalidLoginPayload() {
        Map<String, Object> payload = new HashMap<>();
        payload.put("username", "nonexistent@bank.dev");
        payload.put("password", "WrongPassword999!");
        return payload;
    }

    public static Map<String, Object> blankLoginPayload() {
        Map<String, Object> payload = new HashMap<>();
        payload.put("username", "");
        payload.put("password", "");
        return payload;
    }

    // ── Account payloads ──────────────────────────────────────────────────────

    public static Map<String, Object> checkingAccountPayload() {
        Map<String, Object> payload = new HashMap<>();
        payload.put("accountType",     "CHECKING");
        payload.put("currency",        "USD");
        payload.put("initialDeposit",  500.00);
        return payload;
    }

    public static Map<String, Object> savingsAccountPayload() {
        Map<String, Object> payload = new HashMap<>();
        payload.put("accountType",    "SAVINGS");
        payload.put("currency",       "USD");
        payload.put("initialDeposit", 1000.00);
        return payload;
    }

    public static Map<String, Object> accountPayloadMissingType() {
        Map<String, Object> payload = new HashMap<>();
        payload.put("currency",       "USD");
        payload.put("initialDeposit", 200.00);
        return payload;
    }

    public static Map<String, Object> accountPayloadInvalidType() {
        Map<String, Object> payload = new HashMap<>();
        payload.put("accountType",    "INVALID_TYPE");
        payload.put("currency",       "USD");
        payload.put("initialDeposit", 200.00);
        return payload;
    }

    public static Map<String, Object> accountPayloadNegativeDeposit() {
        Map<String, Object> payload = new HashMap<>();
        payload.put("accountType",    "CHECKING");
        payload.put("currency",       "USD");
        payload.put("initialDeposit", -100.00);
        return payload;
    }

    // ── Transfer payloads ─────────────────────────────────────────────────────

    public static Map<String, Object> transferPayload(String fromId, String toId, double amount) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("fromAccountId", fromId);
        payload.put("toAccountId",   toId);
        payload.put("amount",        amount);
        payload.put("currency",      "USD");
        payload.put("description",   "Test transfer - " + UUID.randomUUID());
        return payload;
    }

    public static Map<String, Object> transferPayloadInsufficientFunds(String fromId, String toId) {
        return transferPayload(fromId, toId, 999_999_999.99);
    }

    public static Map<String, Object> transferPayloadNegativeAmount(String fromId, String toId) {
        return transferPayload(fromId, toId, -50.00);
    }

    public static Map<String, Object> transferPayloadZeroAmount(String fromId, String toId) {
        return transferPayload(fromId, toId, 0.00);
    }

    public static Map<String, Object> transferPayloadSameAccount(String accountId) {
        return transferPayload(accountId, accountId, 100.00);
    }

    public static Map<String, Object> transferPayloadMissingFields() {
        Map<String, Object> payload = new HashMap<>();
        payload.put("amount", 100.00);
        return payload;
    }

    // ── Misc helpers ──────────────────────────────────────────────────────────

    public static String randomAccountId() {
        return UUID.randomUUID().toString();
    }
}
