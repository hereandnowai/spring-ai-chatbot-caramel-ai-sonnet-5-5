import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { FALLBACK_MESSAGES } from '../api/errorMessages';
import { AuthError } from '../auth/authClient';
import { useAuth } from '../auth/AuthProvider';

interface Props {
  /** Shows "Sign in instead". Left out when there is no sign-in screen to go to. */
  onSwitchToSignIn?: () => void;
  autoFocus?: boolean;
}

/**
 * Creates an account. The server checks what was typed, so the browser's own validation is off and
 * one set of messages is shown: each next to its field, or above the button when no single field is
 * at fault.
 */
export function SignUpForm({ onSwitchToSignIn, autoFocus }: Props) {
  const { register } = useAuth();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [failure, setFailure] = useState<AuthError | null>(null);
  const [pending, setPending] = useState(false);
  // Blocks a second submit at once, before the disabled button has rendered.
  const submitting = useRef(false);
  const emailInput = useRef<HTMLInputElement>(null);
  const passwordInput = useRef<HTMLInputElement>(null);

  const emailError = failure?.fieldErrors.find((error) => error.field === 'email')?.message;
  const passwordError = failure?.fieldErrors.find((error) => error.field === 'password')?.message;
  const formError = failure && !emailError && !passwordError ? failure.message : undefined;

  // After a refusal, put the cursor on the first field to correct.
  useEffect(() => {
    if (emailError) {
      emailInput.current?.focus();
    } else if (passwordError) {
      passwordInput.current?.focus();
    }
    // A new refusal moves the focus again, even when its messages are the same as the last one's.
  }, [failure, emailError, passwordError]);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting.current) {
      return;
    }
    submitting.current = true;
    setPending(true);
    setFailure(null);
    try {
      await register(email, password);
    } catch (error) {
      setFailure(
        error instanceof AuthError
          ? error
          : new AuthError({ code: 'INTERNAL_ERROR', message: FALLBACK_MESSAGES.INTERNAL_ERROR }),
      );
    } finally {
      submitting.current = false;
      setPending(false);
    }
  }

  return (
    <form className="auth-form" noValidate onSubmit={submit} aria-labelledby="signup-heading">
      <h1 id="signup-heading">Create your account</h1>

      <div className="auth-form__field">
        <label htmlFor="signup-email">Email</label>
        <input
          ref={emailInput}
          id="signup-email"
          type="email"
          autoComplete="email"
          autoFocus={autoFocus}
          value={email}
          onChange={(e) => setEmail(e.target.value)}
          aria-invalid={emailError ? true : undefined}
          aria-describedby={emailError ? 'signup-email-error' : undefined}
        />
        {emailError && (
          <p className="auth-form__error" id="signup-email-error" role="alert">
            {emailError}
          </p>
        )}
      </div>

      <div className="auth-form__field">
        <label htmlFor="signup-password">Password</label>
        <p className="auth-form__hint" id="signup-password-hint">
          12 characters or more.
        </p>
        <input
          ref={passwordInput}
          id="signup-password"
          type="password"
          autoComplete="new-password"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          aria-invalid={passwordError ? true : undefined}
          aria-describedby={
            passwordError ? 'signup-password-hint signup-password-error' : 'signup-password-hint'
          }
        />
        {passwordError && (
          <p className="auth-form__error" id="signup-password-error" role="alert">
            {passwordError}
          </p>
        )}
      </div>

      {formError && (
        <p className="auth-form__error" role="alert">
          {formError}
        </p>
      )}

      <button type="submit" disabled={pending}>
        Create account
      </button>

      {onSwitchToSignIn && (
        <button type="button" className="auth-form__switch" onClick={onSwitchToSignIn}>
          Sign in instead
        </button>
      )}
    </form>
  );
}
