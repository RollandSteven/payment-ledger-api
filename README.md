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

## Webhooks (transactional outbox)
Register an endpoint with `POST /webhooks {"url": "https://..."}`. Each new transfer writes an outbox row in the same DB transaction as the transfer, so an event is never lost and never sent for a rolled-back transfer. A background worker delivers it with exponential backoff (1s, 2s, 4s, ... up to 6 attempts), then marks it `FAILED`. Inspect state at `GET /webhooks/deliveries`.

Delivery is **at-least-once**: every attempt carries the same `X-Ledger-Event-Id`, so receivers should dedupe on it. Bodies are signed with HMAC-SHA256 in `X-Ledger-Signature` (secret: `ledger.webhook.secret`, change it outside local dev).

Limits: one worker instance only (multiple instances would need `SELECT ... FOR UPDATE SKIP LOCKED`), and there is no authentication, so do not expose this publicly (registering arbitrary URLs is an SSRF risk).

## Load test (k6)
    mvn -DskipTests package
    java -jar target/ledger-0.1.0.jar          # terminal 1
    k6 run load-test/transfers.js              # terminal 2

Each iteration creates one transfer with a unique `Idempotency-Key`; every 10th iteration also replays it and asserts the original transfer id comes back. After the run, the script checks that `/reconciliation` still reports a ledger total of zero.

### Results
Setup: Spring Boot jar (`java -jar`), **H2 in-memory**, k6 and the app on the same laptop: Intel Core i3-8130U (2 cores / 4 threads), 8 GB RAM, Windows 11, JDK 21. Each row is a single run.

| Run | Source accounts | Target rate | k6 iterations/s | p95 (transfer) | Median | Max | Dropped iterations |
|---|---|---|---|---|---|---|---|
| A (cold start) | 20 | 100/s | 91.0 | 598 ms (missed 300 ms target) | 6.2 ms | 2.03 s | 129 (4.3%) |
| B | 20 | 200/s | 197.9 | 44.5 ms | 2.3 ms | 623 ms | 55 (0.5%) |
| C | 1 | 100/s | 99.3 | 2.4 ms | 2.0 ms | 11 ms | 0 |
| D (after restart, first run) | 20 | 100/s | 90.5 | 277.7 ms (barely under target) | 4.5 ms | 657 ms | 40 (1.3%) |
| E (same config, second run) | 20 | 100/s | 99.0 | 18.1 ms | 2.6 ms | 548 ms | 11 (0.4%) |
| F | 1 | 500/s | 462.5 | 124.4 ms | 3.3 ms | 870 ms | 1018 (6.8%) |
| G | 20 | 500/s | 495.4 | 2.1 ms | 1.2 ms | 51 ms | 0 |

What held in every run: 0% failed requests, every replay returned the original transfer id, and `/reconciliation` reported a ledger total of zero afterwards.

Warm-up: the first run after a cold start was slow (598 ms and 277.7 ms p95) and an identical run right after was fast (18.1 ms). This is consistent with JVM warm-up, but two cold starts on a shared laptop are not proof. A warm-up stage in the load script would remove it from the measurement.

Hot-account contention: runs F and G use the same 500/s load and differ only in the number of source accounts. With one source account, 6.8% of iterations were dropped, p95 rose to 124 ms and throughput plateaued around 460/s. With 20 source accounts the same load gave a 2.1 ms p95 and no dropped iterations. Since the same laptop handled the spread load easily, the limit in run F is most likely the row lock that serializes all transfers from one account, not CPU. Each configuration was run once. A single hot account (for example a fee or settlement account) is therefore the design's bottleneck; splitting it into sub-accounts would be the first mitigation to test.

Limits: H2 in memory is not representative of Postgres, single runs only, no warm-up stage, load generator and server share one machine.