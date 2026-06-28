import { ArrowRight, GraduationCap } from 'lucide-react';
import { useState } from 'react';
import { Navigate, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.jsx';
import ErrorBanner from '../components/ErrorBanner.jsx';

export default function LoginPage() {
  const { login, user, isAuthenticated } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [form, setForm] = useState({ email: '', password: '' });
  const [error, setError] = useState(null);
  const [isSubmitting, setSubmitting] = useState(false);

  if (isAuthenticated) {
    return <Navigate to={user?.role === 'TEACHER' ? '/teacher' : '/student'} replace />;
  }

  function updateField(event) {
    setForm((current) => ({ ...current, [event.target.name]: event.target.value }));
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (isSubmitting) return;

    setError(null);
    setSubmitting(true);

    try {
      const nextUser = await login({
        email: form.email.trim(),
        password: form.password
      });
      const destination = location.state?.from?.pathname || (nextUser.role === 'TEACHER' ? '/teacher' : '/student');
      navigate(destination, { replace: true });
    } catch (requestError) {
      setError(requestError);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <main className="login-screen">
      <section className="login-panel" aria-labelledby="login-title">
        <div className="login-brand">
          <span className="brand-mark">
            <GraduationCap size={28} aria-hidden="true" />
          </span>
          <div>
            <h1 id="login-title">Tuition Desk</h1>
            <p>Sign in to continue</p>
          </div>
        </div>

        <ErrorBanner error={error} />

        <form className="form-grid" onSubmit={handleSubmit}>
          <label>
            <span>Email</span>
            <input
              autoComplete="email"
              inputMode="email"
              name="email"
              onChange={updateField}
              required
              type="email"
              value={form.email}
            />
          </label>

          <label>
            <span>Password</span>
            <input
              autoComplete="current-password"
              name="password"
              onChange={updateField}
              required
              type="password"
              value={form.password}
            />
          </label>

          <button
            className="primary-button"
            disabled={isSubmitting}
            type="submit"
          >
            <span>{isSubmitting ? 'Signing in' : 'Sign in'}</span>
            <ArrowRight size={18} aria-hidden="true" />
          </button>
        </form>
      </section>
    </main>
  );
}
