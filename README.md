# Payment ledger API

![CI](https://github.com/RollandSteven/payment-ledger-api/actions/workflows/ci.yml/badge.svg)

A small double-entry ledger built around the failures that matter in payments: client retries, concurrent requests, overdrafts.

## Guarantees
- Every transfer writes two signed entries that sum to zero; money is stored as integer minor units.
- `Idempotency-Key` header is required. Same key and same request returns the original result; same key with a different request returns 422. A unique DB constraint backs this under races.
- Balances are derived from entries, never stored, so they cannot drift. Accounts are row-locked in id order to prevent deadlocks.
- Tests include 20 parallel clients sending the same request with the same key: money moves once.
- `GET /reconciliation` verifies that every transfer and the whole ledger sum to zero.

## Run (free, no database install)
    mvn spring-boot:run          # in-memory H2
    mvn test
    docker compose up -d && mvn spring-boot:run -Dspring-boot.run.profiles=pg   # Postgres

## Try it
    W=$(curl -s -XPOST localhost:8080/accounts -H "Content-Type: application/json" -d "{\"name\":\"world\",\"allowNegative\":true}" | sed "s/.*\"id\":\"\([^\"]*\)\".*/\1/")
    A=$(curl -s -XPOST localhost:8080/accounts -H "Content-Type: application/json" -d "{\"name\":\"alice\"}" | sed "s/.*\"id\":\"\([^\"]*\)\".*/\1/")
    curl -XPOST localhost:8080/transfers -H "Idempotency-Key: k1" -H "Content-Type: application/json" -d "{\"fromAccountId\":\"$W\",\"toAccountId\":\"$A\",\"amountMinor\":1000}"
    curl localhost:8080/accounts/$A/balance

## Known limits (honest scope)
Single currency, no auth, no webhooks yet. Planned: webhook delivery with retries, k6 load test results, multi-currency.
