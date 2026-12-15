/**
 * ERP backend — basic API load test (Jira EPIC-17 / F-17.3).
 *
 * Two concurrent scenarios against a running instance:
 *   browse  — read-heavy: list customers + products (p95 < 500 ms target)
 *   writers — write path: create customers (p95 < 800 ms target)
 *
 * Usage:
 *   k6 run -e BASE_URL=http://localhost:8080 \
 *          -e IDENTIFIER=<user-with-customers:read+create> \
 *          -e PASSWORD=<password> \
 *          perf/k6/erp-load-test.js
 *
 * Smoke mode (quick sanity, ~90 s):
 *   k6 run -e SMOKE=true -e IDENTIFIER=... -e PASSWORD=... perf/k6/erp-load-test.js
 *
 * Prereqs: the target DB must have the Flyway migrations applied (the seeded
 * SUPERADMIN from V4 works) and Redis reachable for login-abuse protection.
 */
import http from 'k6/http';
import { check, group, sleep } from 'k6';
import { Trend } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const IDENTIFIER = __ENV.IDENTIFIER || '';
const PASSWORD = __ENV.PASSWORD || '';
const SMOKE = (__ENV.SMOKE || 'false').toLowerCase() === 'true';

const readLatency = new Trend('erp_read_latency_ms');
const writeLatency = new Trend('erp_write_latency_ms');

const stages = SMOKE
    ? [
          { duration: '20s', target: 5 },
          { duration: '50s', target: 5 },
          { duration: '20s', target: 0 },
      ]
    : [
          { duration: '2m', target: 50 },
          { duration: '5m', target: 50 },
          { duration: '1m', target: 0 },
      ];

export const options = {
    scenarios: {
        browse: {
            executor: 'ramping-vus',
            exec: 'browse',
            stages: stages,
            gracefulRampDown: '30s',
        },
        writers: {
            executor: 'ramping-vus',
            exec: 'writeCustomers',
            // keep the write scenario small: every iteration creates a real row
            stages: stages.map((s) => ({ duration: s.duration, target: Math.max(1, Math.round(s.target / 10)) })),
            gracefulRampDown: '30s',
        },
    },
    thresholds: {
        http_req_failed: ['rate<0.01'],
        checks: ['rate>0.99'],
        'http_req_duration{scenario:browse}': ['p(95)<500'],
        'http_req_duration{scenario:writers}': ['p(95)<800'],
    },
};

export function setup() {
    if (!IDENTIFIER || !PASSWORD) {
        throw new Error('Set IDENTIFIER and PASSWORD env vars for the load-test user.');
    }
    const res = http.post(
        `${BASE_URL}/api/v1/auth/login`,
        JSON.stringify({ identifier: IDENTIFIER, password: PASSWORD }),
        { headers: { 'Content-Type': 'application/json' } }
    );
    check(res, { 'login succeeded': (r) => r.status === 200 });
    if (res.status !== 200) {
        throw new Error(`Login failed with status ${res.status}: ${res.body}`);
    }
    const token = res.json().accessToken;
    if (!token) {
        throw new Error('Login response did not contain accessToken.');
    }
    return { token: token };
}

export function browse(data) {
    const auth = { headers: { Authorization: `Bearer ${data.token}` } };

    group('browse customers', () => {
        const res = http.get(`${BASE_URL}/api/v1/customers?page=0&size=20`, auth);
        readLatency.add(res.timings.duration);
        check(res, { 'customers list 200': (r) => r.status === 200 });
    });

    group('browse products', () => {
        const res = http.get(`${BASE_URL}/api/v1/products?page=0&size=20`, auth);
        readLatency.add(res.timings.duration);
        check(res, { 'products list 200': (r) => r.status === 200 });
    });

    sleep(1);
}

export function writeCustomers(data) {
    const auth = {
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${data.token}` },
    };
    const payload = {
        code: `LOAD-${Date.now()}-${__VU}-${__ITER}`, // unique: avoids 409 on code uniqueness
        legalName: `Load Test Customer VU${__VU} IT${__ITER}`,
        displayName: `Load Test ${__VU}-${__ITER}`,
        creditLimit: 1000.0,
        creditDays: 30,
    };
    const res = http.post(`${BASE_URL}/api/v1/customers`, JSON.stringify(payload), auth);
    writeLatency.add(res.timings.duration);
    check(res, { 'customer created 201/200': (r) => r.status === 201 || r.status === 200 });
    sleep(2);
}
