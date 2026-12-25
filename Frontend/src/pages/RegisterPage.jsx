import { useState } from 'react';
import AuthLayout from '../components/AuthLayout.jsx';
import { useAuth } from '../auth/AuthContext.jsx';
import '../styles/auth.css';

function RegisterPage() {
  const { register } = useAuth();
  const [form, setForm] = useState({ fullName: '', email: '', password: '' });
  const [error, setError] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);

  async function handleSubmit(event) {
    event.preventDefault();
    setError('');
    setIsSubmitting(true);

    try {
      await register(form);
    } catch (requestError) {
      const fieldErrors = requestError.response?.data?.errors;
      setError(
        requestError.response?.data?.detail ||
          (fieldErrors ? Object.values(fieldErrors).join(' ') : '') ||
          'Unable to create your account right now. Please try again.',
      );
    } finally {
      setIsSubmitting(false);
    }
  }

  return (
    <AuthLayout
      eyebrow="GET STARTED"
      title="Create your account"
      description="Set up your StockWise workspace in just a few steps."
      footerText="Already have an account?"
      footerLink="/login"
      footerLinkText="Sign in"
    >
      <form className="auth-form" onSubmit={handleSubmit}>
        {error && (
          <div className="auth-error" role="alert">
            {error}
          </div>
        )}

        <label className="auth-field">
          <span>Full name</span>
          <input
            type="text"
            name="fullName"
            autoComplete="name"
            placeholder="Your name"
            value={form.fullName}
            onChange={(event) =>
              setForm({ ...form, fullName: event.target.value })
            }
            minLength={2}
            maxLength={100}
            required
          />
        </label>

        <label className="auth-field">
          <span>Email address</span>
          <input
            type="email"
            name="email"
            autoComplete="email"
            placeholder="you@company.com"
            value={form.email}
            onChange={(event) => setForm({ ...form, email: event.target.value })}
            maxLength={255}
            required
          />
        </label>

        <label className="auth-field">
          <span>Password</span>
          <input
            type="password"
            name="new-password"
            autoComplete="new-password"
            placeholder="At least 12 characters"
            value={form.password}
            onChange={(event) =>
              setForm({ ...form, password: event.target.value })
            }
            minLength={12}
            maxLength={72}
            required
          />
          <small>Use 12–72 characters. Your password is stored as a BCrypt hash.</small>
        </label>

        <button className="auth-submit" type="submit" disabled={isSubmitting}>
          {isSubmitting ? (
            <>
              <span className="loading-spinner loading-spinner--light" />
              Creating account…
            </>
          ) : (
            'Create account'
          )}
        </button>
      </form>

      <p className="auth-form-note">
        Registration creates a <strong>STAFF</strong> account. Contact an
        administrator if your role needs to change.
      </p>
    </AuthLayout>
  );
}

export default RegisterPage;
