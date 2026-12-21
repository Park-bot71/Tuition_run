import http from 'k6/http';
import { check } from 'k6';

export function login(baseUrl, email, password) {
  const res = http.post(
    `${baseUrl}/auth/login`,
    JSON.stringify({ email, password }),
    { headers: { 'Content-Type': 'application/json' } }
  );
  const ok = check(res, {
    'login status 200': (r) => r.status === 200,
    'login returns token': (r) => Boolean(r.json('accessToken')),
  });
  if (!ok) {
    throw new Error(`Login failed for ${email}: HTTP ${res.status} ${res.body}`);
  }
  return res.json('accessToken');
}
