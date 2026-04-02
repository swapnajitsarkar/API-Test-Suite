package com.banking.config;

/**
 * Centralised API configuration.
 *
 * Values are resolved in priority order:
 *   1. JVM system property  (-Dbase.url=...)
 *   2. Environment variable (BASE_URL=...)
 *   3. Hard-coded default  (localhost for local dev)
 *
 * Override at runtime, e.g.:
 *   mvn test -Dbase.url=https://staging.bank.internal -Dadmin.username=admin -Dadmin.password=secret
 */
public final class ApiConfig {

    private ApiConfig() {}

    // ── Base URL ──────────────────────────────────────────────────────────────
    public static final String BASE_URL = resolve("base.url", "BASE_URL", "http://localhost:8080");

    // ── API versioning ────────────────────────────────────────────────────────
    public static final String API_V1 = "/api/v1";

    // ── Endpoint paths ────────────────────────────────────────────────────────
    public static final String AUTH_LOGIN        = API_V1 + "/auth/login";
    public static final String AUTH_REGISTER     = API_V1 + "/auth/register";
    public static final String AUTH_REFRESH      = API_V1 + "/auth/refresh";
    public static final String AUTH_LOGOUT       = API_V1 + "/auth/logout";

    public static final String ACCOUNTS_BASE     = API_V1 + "/accounts";
    public static final String ACCOUNTS_BY_ID    = API_V1 + "/accounts/{id}";
    public static final String ACCOUNTS_BALANCE  = API_V1 + "/accounts/{id}/balance";
    public static final String ACCOUNTS_FREEZE   = API_V1 + "/accounts/{id}/freeze";
    public static final String ACCOUNTS_UNFREEZE = API_V1 + "/accounts/{id}/unfreeze";

    public static final String TRANSFERS_BASE    = API_V1 + "/transfers";
    public static final String TRANSFERS_BY_ID   = API_V1 + "/transfers/{id}";

    public static final String TRANSACTIONS_BASE = API_V1 + "/transactions";
    public static final String TRANSACTIONS_ACC  = API_V1 + "/accounts/{id}/transactions";

    // ── Seeded admin credentials (local / CI dev only) ────────────────────────
    public static final String ADMIN_USERNAME = resolve("admin.username", "ADMIN_USERNAME", "admin@bank.dev");
    public static final String ADMIN_PASSWORD = resolve("admin.password", "ADMIN_PASSWORD", "Admin@1234!");

    // ── Timeouts (ms) ────────────────────────────────────────────────────────
    public static final int CONNECTION_TIMEOUT = 5_000;
    public static final int READ_TIMEOUT       = 15_000;

    // ── Helpers ───────────────────────────────────────────────────────────────
    private static String resolve(String sysProp, String envVar, String defaultValue) {
        String val = System.getProperty(sysProp);
        if (val != null && !val.isBlank()) return val;
        val = System.getenv(envVar);
        if (val != null && !val.isBlank()) return val;
        return defaultValue;
    }
}
