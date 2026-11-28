import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import App from '../src/App';
import { me, register } from '../src/auth/authClient';
import { AuthProvider } from '../src/auth/AuthProvider';

vi.mock('../src/auth/authClient', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../src/auth/authClient')>();
  return { ...actual, me: vi.fn(), register: vi.fn() };
});

const USER = { id: '7b0e2f4c-1111-4222-8333-944455566677', email: 'ana@example.com' };
const CHAT_HEADING = { name: 'Caramel AI Tech Support' };

function renderApp() {
  render(
    <AuthProvider>
      <App />
    </AuthProvider>,
  );
}

describe('App sign-up', () => {
  beforeEach(() => {
    // Signed out on arrival; signed in from then on.
    vi.mocked(me).mockReset().mockResolvedValueOnce(null).mockResolvedValue(USER);
    vi.mocked(register).mockReset().mockResolvedValue(USER);
  });

  it('shows the sign-up form, and no chat, to a visitor', async () => {
    renderApp();

    expect(await screen.findByRole('heading', { name: 'Create your account' })).toBeInTheDocument();
    expect(screen.queryByRole('heading', CHAT_HEADING)).not.toBeInTheDocument();
    expect(screen.queryByRole('log')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Ask a question about LLM inference')).not.toBeInTheDocument();
    // There is no sign-in screen to switch to yet.
    expect(screen.queryByRole('button', { name: 'Sign in instead' })).not.toBeInTheDocument();
  });

  it('opens the chat after sign-up, without reloading the page', async () => {
    // A submit the app did not handle would make the browser load a new page.
    const unhandled: boolean[] = [];
    const watch = (event: Event) => unhandled.push(!event.defaultPrevented);
    window.addEventListener('submit', watch);
    renderApp();

    await userEvent.type(await screen.findByLabelText('Email'), USER.email);
    await userEvent.type(screen.getByLabelText('Password'), 'a long password');
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }));

    expect(await screen.findByRole('heading', CHAT_HEADING)).toBeInTheDocument();
    expect(screen.getByLabelText('Ask a question about LLM inference')).toBeEnabled();
    expect(screen.queryByRole('heading', { name: 'Create your account' })).not.toBeInTheDocument();
    expect(register).toHaveBeenCalledExactlyOnceWith(USER.email, 'a long password');
    expect(unhandled).toEqual([false]);
    window.removeEventListener('submit', watch);
  });
});
