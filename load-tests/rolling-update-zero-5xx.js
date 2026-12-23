import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter } from 'k6/metrics';
import { login } from './lib/auth.js';

const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8080').replace(/\/$/, '');
const http5xx = new Counter('http_5xx_responses');

export const options = {
  scenarios: {
    rolling_update_probe: {
      executor: 'constant-arrival-rate',
      rate: Number(__ENV.TARGET_RPS || 30),
      timeUnit: '1s',
      duration: __ENV.DURATION || '90s',
      preAllocatedVUs: 20,
      maxVUs: 60,
    },
  },
  thresholds: {
    http_5xx_responses: ['count==0'],
  },
};

export function setup() {
  return {
    teacherToken: login(BASE_URL, __ENV.TEACHER_EMAIL || 'teacher@example.com', __ENV.TEACHER_PASSWORD || 'ChangeMe123!'),
  };
}

export default function (data) {
  const res = http.get(`${BASE_URL}/api/teachers/dashboard/stats`, {
    headers: { Authorization: `Bearer ${data.teacherToken}` },
  });
  if (res.status >= 500) {
    http5xx.add(1);
  }
  check(res, { 'status 200': (r) => r.status === 200 });
  sleep(0.01);
}
