import http from 'k6/http';
import { check, sleep } from 'k6';
import { login } from './lib/auth.js';

const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8080').replace(/\/$/, '');
const TEACHER_EMAIL = __ENV.TEACHER_EMAIL || 'teacher@example.com';
const TEACHER_PASSWORD = __ENV.TEACHER_PASSWORD || 'ChangeMe123!';
const STUDENT_EMAIL = __ENV.STUDENT_EMAIL || 'class9.student01@example.com';
const STUDENT_PASSWORD = __ENV.STUDENT_PASSWORD || 'ChangeMe123!';

export const options = {
  scenarios: {
    repeat_reads: {
      executor: 'constant-vus',
      vus: Number(__ENV.VUS || 20),
      duration: __ENV.DURATION || '30s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<200'],
  },
};

export function setup() {
  return {
    teacherToken: login(BASE_URL, TEACHER_EMAIL, TEACHER_PASSWORD),
    studentToken: login(BASE_URL, STUDENT_EMAIL, STUDENT_PASSWORD),
  };
}

export default function (data) {
  const teacherHeaders = { Authorization: `Bearer ${data.teacherToken}` };
  const studentHeaders = { Authorization: `Bearer ${data.studentToken}` };

  const roll = Math.random();
  let res;
  if (roll < 0.35) {
    res = http.get(`${BASE_URL}/api/teachers/dashboard/stats`, {
      headers: teacherHeaders,
      tags: { endpoint: 'teacher_dashboard_stats' },
    });
  } else if (roll < 0.6) {
    const cls = Math.random() < 0.5 ? 'CLASS_9' : 'CLASS_10';
    res = http.get(`${BASE_URL}/api/teachers/dashboard/classes/${cls}/stats`, {
      headers: teacherHeaders,
      tags: { endpoint: 'class_stats' },
    });
  } else if (roll < 0.85) {
    const cls = Math.random() < 0.5 ? 'class-9' : 'class-10';
    res = http.get(`${BASE_URL}/api/teachers/students/${cls}`, {
      headers: teacherHeaders,
      tags: { endpoint: 'class_roster' },
    });
  } else {
    res = http.get(`${BASE_URL}/api/students/dashboard/summary`, {
      headers: studentHeaders,
      tags: { endpoint: 'student_summary' },
    });
  }

  check(res, { 'status is 200': (r) => r.status === 200 });
  sleep(0.05);
}
