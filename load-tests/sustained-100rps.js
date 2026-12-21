import http from 'k6/http';
import { check } from 'k6';
import { login } from './lib/auth.js';

const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8080').replace(/\/$/, '');

export const options = {
  scenarios: {
    sustained_100rps: {
      executor: 'constant-arrival-rate',
      rate: Number(__ENV.TARGET_RPS || 100),
      timeUnit: '1s',
      duration: __ENV.DURATION || '60s',
      preAllocatedVUs: 40,
      maxVUs: 150,
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<250', 'p(99)<500'],
  },
};

export function setup() {
  return {
    teacherToken: login(BASE_URL, __ENV.TEACHER_EMAIL || 'teacher@example.com', __ENV.TEACHER_PASSWORD || 'ChangeMe123!'),
    studentToken: login(BASE_URL, __ENV.STUDENT_EMAIL || 'class9.student01@example.com', __ENV.STUDENT_PASSWORD || 'ChangeMe123!'),
  };
}

export default function (data) {
  const teacherHeaders = { Authorization: `Bearer ${data.teacherToken}` };
  const studentHeaders = { Authorization: `Bearer ${data.studentToken}` };

  const roll = Math.random();
  let res;
  if (roll < 0.30) {
    res = http.get(`${BASE_URL}/api/teachers/dashboard/stats`, { headers: teacherHeaders, tags: { endpoint: 'dashboard_stats' } });
  } else if (roll < 0.50) {
    res = http.get(`${BASE_URL}/api/teachers/dashboard/classes/CLASS_9/stats`, { headers: teacherHeaders, tags: { endpoint: 'class_9_stats' } });
  } else if (roll < 0.70) {
    res = http.get(`${BASE_URL}/api/teachers/students/class-10`, { headers: teacherHeaders, tags: { endpoint: 'class_10_roster' } });
  } else if (roll < 0.85) {
    res = http.get(`${BASE_URL}/api/teachers/submissions/paged?page=0&size=20`, { headers: teacherHeaders, tags: { endpoint: 'submissions_paged' } });
  } else {
    res = http.get(`${BASE_URL}/api/students/dashboard/summary`, { headers: studentHeaders, tags: { endpoint: 'student_summary' } });
  }

  check(res, { 'status 200': (r) => r.status === 200 });
}
