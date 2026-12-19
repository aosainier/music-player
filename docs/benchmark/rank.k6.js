import http from 'k6/http';
import { Rate } from 'k6/metrics';

const paths = {
    redis: '/rank/list?type=day&limit=20',
    db: '/songs/ranking',
};

const target = __ENV.RANK_TARGET || 'redis';
if (target !== 'redis' && target !== 'db') {
    throw new Error('RANK_TARGET must be redis or db');
}

const vus = Number(__ENV.BENCH_VUS || '50');
if (!Number.isInteger(vus) || vus < 1 || vus > 100) {
    throw new Error('BENCH_VUS must be an integer between 1 and 100');
}

const baseUrl = (__ENV.BASE_URL || 'http://localhost:5173/api').replace(/\/+$/, '');
const url = baseUrl + paths[target];
const rankErrorRate = new Rate('rank_error_rate');

export const options = {
    scenarios: {
        [target]: {
            executor: 'constant-vus',
            vus,
            duration: '30s',
            gracefulStop: '5s',
        },
    },
    summaryTrendStats: ['avg', 'p(95)'],
};

export default function () {
    const response = http.get(url, {
        headers: { Accept: 'application/json' },
        redirects: 0,
        timeout: '5s',
    });

    let success = false;
    if (response.status === 200) {
        try {
            const body = response.json();
            success = body?.success === true && Array.isArray(body.data);
        } catch {
            // A malformed or non-JSON response is an error even with HTTP 200.
        }
    }
    rankErrorRate.add(!success);
}
