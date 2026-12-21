import http from 'k6/http';
import { Rate } from 'k6/metrics';

const origin = __ENV.BASE_URL || 'http://127.0.0.1:8080';
if (!/^https?:\/\/(?:localhost|127\.0\.0\.1|\[::1\])(?::\d{1,5})?(?:\/api)?\/?$/.test(origin)) {
    throw new Error('BASE_URL must be a local loopback origin, optionally ending in /api');
}
const url = origin.replace(/\/$/, '') + '/report/mine?page=1&pageSize=20';

const token = __ENV.BENCH_AUTH_TOKEN;
if (!token || /\s/.test(token)) {
    throw new Error('Set BENCH_AUTH_TOKEN to the raw access token of the isolated test account');
}

const vus = Number(__ENV.BENCH_VUS || '50');
if (vus !== 50 && vus !== 100) {
    throw new Error('BENCH_VUS must be 50 or 100');
}
const warmup = __ENV.BENCH_WARMUP === '1';
const durationSeconds = warmup ? 5 : 30;
const errorRate = new Rate('auth_error_rate');

export const options = {
    scenarios: {
        authorized_reads: {
            executor: 'constant-vus',
            vus,
            duration: `${durationSeconds}s`,
            gracefulStop: '5s',
        },
    },
    summaryTrendStats: ['avg', 'p(95)'],
    thresholds: { auth_error_rate: ['rate==0'] },
};

export default function () {
    const response = http.get(url, {
        headers: { Accept: 'application/json', Authorization: `Bearer ${token}` },
        redirects: 0,
        timeout: '5s',
    });

    let success = false;
    if (response.status === 200) {
        try {
            const body = response.json();
            const page = body?.data;
            success = body?.success === true && body.code === 0
                && page?.page === 1 && page.pageSize === 20 && page.total === 0
                && Array.isArray(page.items) && page.items.length === 0;
        } catch {
            // Non-JSON responses are counted as errors.
        }
    }
    errorRate.add(!success);
}

export function handleSummary(data) {
    const requests = data.metrics.http_reqs?.values;
    const latency = data.metrics.http_req_duration?.values;
    const errors = data.metrics.auth_error_rate?.values;
    const result = {
        mode: __ENV.BENCH_MODE || null,
        iteration: __ENV.BENCH_ITERATION || null,
        warmup,
        vus,
        durationSeconds,
        actualDurationSeconds: data.state.testRunDurationMs / 1000,
        requests: requests?.count ?? 0,
        qps: requests?.rate ?? null,
        avgMs: latency?.avg ?? null,
        p95Ms: latency?.['p(95)'] ?? null,
        errors: errors?.passes ?? 0,
        errorRate: errors?.rate ?? null,
    };
    const json = JSON.stringify(result, null, 2) + '\n';
    const output = { stdout: json };
    if (__ENV.BENCH_RESULT_FILE) {
        output[__ENV.BENCH_RESULT_FILE] = json;
    }
    return output;
}
