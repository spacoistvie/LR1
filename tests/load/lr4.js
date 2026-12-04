import http from 'k6/http';
import { check } from 'k6';
import { Counter } from 'k6/metrics';

const upstream = new Counter('upstream_502_503_504');
const valid = new Counter('valid_responses');
const account = '550e8400-e29b-41d4-a716-446655440000';
export const options = {
  scenarios: {
    requests: {
      executor: 'ramping-arrival-rate',
      startRate: 5,
      timeUnit: '1s',
      preAllocatedVUs: 30,
      maxVUs: 100,
      stages: __ENV.MODE === 'availability'
        ? [{ duration: '10s', target: 15 }, { duration: '2m40s', target: 15 }, { duration: '10s', target: 0 }]
        : [{ duration: '30s', target: 120 }, { duration: '2m', target: 120 }, { duration: '30s', target: 0 }],
    },
  },
  thresholds: { checks: ['rate==1'], upstream_502_503_504: ['count==0'], valid_responses: ['count>0'] },
};
export default function () {
  const response = http.get(
    __ENV.TARGET + '/api/orders?accountId=' + account,
    { headers: { Host: __ENV.INGRESS_HOST }, timeout: '5s' },
  );
  upstream.add([502, 503, 504].includes(response.status) ? 1 : 0);
  const ok = check(response, { 'orders returns HTTP 200': (r) => r.status === 200 });
  valid.add(ok ? 1 : 0);
}
