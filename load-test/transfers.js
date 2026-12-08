// k6 load test for the ledger API.
// Run:  k6 run load-test/transfers.js
// Tune: k6 run -e RATE=200 -e DURATION=60s -e SOURCES=20 load-test/transfers.js
import http from 'k6/http';
import { check } from 'k6';

const BASE = __ENV.BASE_URL || 'http://localhost:8080';
const SOURCES = Number(__ENV.SOURCES || 20); // more source accounts = less lock contention on one hot account
const SINKS = 20;
const JSON_HDR = { 'Content-Type': 'application/json' };

export const options = {
  scenarios: {
    transfers: {
      executor: 'constant-arrival-rate',
      rate: Number(__ENV.RATE || 100), timeUnit: '1s', duration: __ENV.DURATION || '30s',
      preAllocatedVUs: 50, maxVUs: 300,
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    'http_req_duration{name:transfer}': ['p(95)<300'],
    checks: ['rate>0.99'],
  },
};

function account(name, allowNegative) {
  const r = http.post(`${BASE}/accounts`, JSON.stringify({ name, allowNegative }), { headers: JSON_HDR });
  return r.json('id');
}

export function setup() {
  const sources = Array.from({ length: SOURCES }, (_, i) => account(`src-${i}`, true));
  const sinks = Array.from({ length: SINKS }, (_, i) => account(`sink-${i}`, false));
  return { sources, sinks };
}

export default function (d) {
  const body = JSON.stringify({
    fromAccountId: d.sources[Math.floor(Math.random() * d.sources.length)],
    toAccountId: d.sinks[Math.floor(Math.random() * d.sinks.length)],
    amountMinor: 1 + Math.floor(Math.random() * 1000),
  });
  const params = { headers: { ...JSON_HDR, 'Idempotency-Key': `k-${__VU}-${__ITER}-${Date.now()}` }, tags: { name: 'transfer' } };
  const res = http.post(`${BASE}/transfers`, body, params);
  check(res, { 'transfer 200': (r) => r.status === 200 });

  // every 10th iteration: client "retries" with the same key; server must return the original transfer
  if (__ITER % 10 === 0 && res.status === 200) {
    const retry = http.post(`${BASE}/transfers`, body, { ...params, tags: { name: 'replay' } });
    check(retry, { 'replay 200': (r) => r.status === 200, 'replay same transfer id': (r) => r.json('id') === res.json('id') });
  }
}

export function teardown() {
  const rec = http.get(`${BASE}/reconciliation`).json();
  console.log(`reconciliation ok=${rec.ok} ledgerTotalMinor=${rec.ledgerTotalMinor} unbalanced=${rec.unbalancedTransfers.length}`);
  check(rec, { 'ledger reconciles to zero after load': (r) => r.ok === true });
}
