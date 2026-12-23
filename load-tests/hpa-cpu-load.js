import http from 'k6/http';
import { check } from 'k6';
import { login } from './lib/auth.js';

const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8080').replace(/\/$/, '');

export const options = {
  scenarios: {
    hpa_cpu_load: {
      executor: 'ramping-vus',
      startVUs: 10,
      stages: [
        { duration: '20s', target: 60 },
        { duration: '90s', target: 100 },
        { duration: '20s', target: 10 },
      ],
    },
  },
};

export function setup() {
  return {
    teacherToken: login(BASE_URL, __ENV.TEACHER_EMAIL || 'teacher@example.com', __ENV.TEACHER_PASSWORD || 'ChangeMe123!'),
  };
}

export default function (data) {
  const res = http.get(`${BASE_URL}/api/teachers/submissions/paged?page=0&size=50`, {
    headers: { Authorization: `Bearer ${data.teacherToken}` },
  });
  check(res, { 'status 200': (r) => r.status === 200 });
}
