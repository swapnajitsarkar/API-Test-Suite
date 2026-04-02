# Banking API Test Suite

Automated REST API test suite for a Spring Boot banking system — built with **Rest Assured 5**, **Java 17**, and **TestNG 7**.

---

## Coverage

| Module | Tests | What's covered |
|---|---|---|
| **Auth** | 14 | Registration, login, JWT structure, token refresh, logout, 401/403 for missing/malformed/expired tokens |
| **Accounts** | 15 | Create (CHECKING/SAVINGS), validation errors, owner vs. other-user access (403), balance, freeze/unfreeze (admin-only), soft-delete |
| **Transactions** | 16 | Fund transfers, ACID rollback (insufficient funds, frozen accounts), self-transfer, zero/negative amounts, cross-user 403, transaction history (DEBIT/CREDIT entries) |
| **Total** | **45** | |

---

## Tech Stack

| Tool | Version | Purpose |
|---|---|---|
| Java | 17 | Language |
| Maven | 3.9+ | Build & dependency management |
| Rest Assured | 5.4.0 | HTTP client + assertion DSL |
| TestNG | 7.9.0 | Test runner, grouping, ordering |
| Jackson | 2.16 | JSON serialisation |
| Lombok | 1.18 | Boilerplate reduction on model classes |
| JavaFaker | 1.0.2 | Randomised, realistic test data |
| Logback | 1.4 | Structured test run logging |

---

## Project Structure

```
banking-api-test-suite/
├── pom.xml
├── testng.xml                          # Suite definition — groups by module
├── src/test/
│   ├── java/com/banking/
│   │   ├── base/
│   │   │   └── BaseTest.java           # RestAssured config, token helpers, shared state
│   │   ├── config/
│   │   │   └── ApiConfig.java          # Base URL, endpoint constants, timeouts
│   │   ├── specs/
│   │   │   └── RequestSpecs.java       # Reusable authenticated/unauthenticated specs
│   │   ├── models/
│   │   │   └── Models.java             # Request/response POJOs
│   │   ├── utils/
│   │   │   └── TestDataFactory.java    # Faker-based payload generators
│   │   └── tests/
│   │       ├── auth/AuthTests.java         # 14 auth test cases
│   │       ├── accounts/AccountTests.java  # 15 account test cases
│   │       └── transactions/
│   │           └── TransactionTests.java   # 16 transaction test cases
│   └── resources/
│       └── logback-test.xml
└── .gitignore
```

---

## Quick Start

### Prerequisites

- Java 17+
- Maven 3.9+
- A running instance of the banking Spring Boot API

### Run all tests

```bash
mvn test
```

### Run a single module

```bash
mvn test -Dgroups=auth
mvn test -Dgroups=accounts
mvn test -Dgroups=transactions
```

### Override the target environment

```bash
mvn test \
  -Dbase.url=https://staging.bank.internal \
  -Dadmin.username=admin@bank.dev \
  -Dadmin.password=YourSecurePassword
```

Or export environment variables:

```bash
export BASE_URL=https://staging.bank.internal
export ADMIN_USERNAME=admin@bank.dev
export ADMIN_PASSWORD=YourSecurePassword
mvn test
```

---

## Design Decisions

### Reusable request specs (`RequestSpecs.java`)
All tests get their base URI, content-type headers, timeouts, and logging from a single factory. No test class ever hard-codes a URL or header.

### Centralised config (`ApiConfig.java`)
Every endpoint path is a named constant. Changing the API versioning prefix (`/api/v1`) is a one-line edit.

### Randomised test data (`TestDataFactory.java`)
JavaFaker generates unique usernames and emails per run, preventing false passes from cached state and making tests safe to run in parallel.

### ACID rollback verification
Failed-transfer tests always issue a follow-up `GET /balance` and assert the value is identical to pre-transfer state — confirming the database transaction was genuinely rolled back, not just that the HTTP response said it failed.

### Module grouping (`testng.xml`)
Tests are tagged `auth`, `accounts`, or `transactions`. CI pipelines can run only the impacted module on a targeted deploy.

---

## CI / CD

### GitHub Actions example

```yaml
name: API Tests

on:
  push:
    branches: [main, develop]
  pull_request:

jobs:
  test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          java-version: '17'
          distribution: 'temurin'
      - name: Run API tests
        run: mvn test
        env:
          BASE_URL: ${{ secrets.STAGING_BASE_URL }}
          ADMIN_USERNAME: ${{ secrets.ADMIN_USERNAME }}
          ADMIN_PASSWORD: ${{ secrets.ADMIN_PASSWORD }}
      - name: Upload test report
        if: always()
        uses: actions/upload-artifact@v4
        with:
          name: testng-report
          path: target/surefire-reports/
```

---

## Reports

TestNG generates an HTML report at `target/surefire-reports/` after each run. Logback writes structured logs to `target/test-logs/banking-tests.log`.
