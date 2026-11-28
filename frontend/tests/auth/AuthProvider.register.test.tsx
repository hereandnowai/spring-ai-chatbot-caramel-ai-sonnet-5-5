import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider, useAuth } from '../../src/auth/AuthProvider';
import { AuthError, me, register } from '../../src/auth/authClient';

vi.mock('../../src/auth/authClient', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../src/auth/authClient')>();
  return { ...actual, me: vi.fn(), register: vi.fn() };
});

const USER = { id: '7b0e2f4c-1111-4222-8333-944455566677', email: 'ana@example.com' };

/** Shows what the provider holds, and offers its register action as a button. */
function Probe({ onRefused }: { onRefused: (error: unknown) => void }) {
  const auth = useAuth();
  return (
    <div>
      <p>status: {auth.status}</p>
      <p>user: {auth.user === null ? 'none' : `${auth.user.id} ${auth.user.email}`}</p>
      <button type="button" onClick={() => void auth.register('ana@example.com', 'a long password').catch(onRefused)}>
        register
      </button>
    </div>
  );
}

function renderProbe(onRefused: (error: unknown) => void = () => undefined) {
  render(
    <AuthProvider>
      <Probe onRefused={onRefused} />
    </AuthProvider>,
  );
}

describe('AuthProvider register', () => {
  beforeEach(() => {
    vi.mocked(me).mockReset().mockResolvedValue(null);
    vi.mocked(register).mockReset();
  });

  it('starts signed out, with no user', async () => {
    renderProbe();

    expect(await screen.findByText('status: signedOut')).toBeInTheDocument();
    expect(screen.getByText('user: none')).toBeInTheDocument();
  });

  it('is signed in as the new user once sign-up succeeds', async () => {
    vi.mocked(register).mockResolvedValue(USER);
    renderProbe();
    await screen.findByText('status: signedOut');

    await userEvent.click(screen.getByRole('button', { name: 'register' }));

    expect(await screen.findByText('status: signedIn')).toBeInTheDocument();
    expect(screen.getByText(`user: ${USER.id} ${USER.email}`)).toBeInTheDocument();
    expect(register).toHaveBeenCalledExactlyOnceWith('ana@example.com', 'a long password');
  });

  it('passes a refusal on to the caller and stays signed out', async () => {
    const refusal = new AuthError({ code: 'EMAIL_UNAVAILABLE', message: "We couldn't create an account." });
    vi.mocked(register).mockRejectedValue(refusal);
    const onRefused = vi.fn();
    renderProbe(onRefused);
    await screen.findByText('status: signedOut');

    await userEvent.click(screen.getByRole('button', { name: 'register' }));

    await vi.waitFor(() => expect(onRefused).toHaveBeenCalledExactlyOnceWith(refusal));
    expect(screen.getByText('status: signedOut')).toBeInTheDocument();
    expect(screen.getByText('user: none')).toBeInTheDocument();
  });

  it('refuses to be used outside the provider', () => {
    // React reports the thrown error on the console; keep the test output clean.
    const quiet = vi.spyOn(console, 'error').mockImplementation(() => undefined);

    expect(() => render(<Probe onRefused={() => undefined} />)).toThrow('AuthProvider');

    quiet.mockRestore();
  });
});
