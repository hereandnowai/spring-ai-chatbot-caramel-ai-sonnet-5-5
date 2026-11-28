import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { FALLBACK_MESSAGES } from '../../src/api/errorMessages';
import { AuthError } from '../../src/auth/authClient';
import { useAuth } from '../../src/auth/AuthProvider';
import { SignUpForm } from '../../src/components/SignUpForm';

vi.mock('../../src/auth/AuthProvider', () => ({ useAuth: vi.fn() }));

const register = vi.fn<(email: string, password: string) => Promise<void>>();

const email = () => screen.getByLabelText('Email');
const password = () => screen.getByLabelText('Password');
const submit = () => screen.getByRole('button', { name: 'Create account' });

async function fillAndSubmit() {
  await userEvent.type(email(), 'ana@example.com');
  await userEvent.type(password(), 'a long password');
  await userEvent.click(submit());
}

/** The element that describes the input and announces its refusal. */
function errorOf(input: HTMLElement): HTMLElement | undefined {
  return (input.getAttribute('aria-describedby') ?? '')
    .split(' ')
    .map((id) => document.getElementById(id))
    .find((element): element is HTMLElement => element?.getAttribute('role') === 'alert');
}

function refusal(fieldErrors: AuthError['fieldErrors']) {
  return new AuthError({ code: 'INVALID_REQUEST', message: 'Check your email and password.', fieldErrors });
}

beforeEach(() => {
  register.mockReset().mockResolvedValue(undefined);
  vi.mocked(useAuth).mockReturnValue({ status: 'signedOut', user: null, register } as ReturnType<typeof useAuth>);
});

describe('SignUpForm', () => {
  it('asks for an email and a new password, in a way password managers understand', () => {
    render(<SignUpForm />);

    expect(screen.getByRole('heading', { name: 'Create your account' })).toBeInTheDocument();
    expect(email()).toHaveAttribute('type', 'email');
    expect(email()).toHaveAttribute('autocomplete', 'email');
    expect(email()).toHaveAttribute('id', 'signup-email');
    expect(password()).toHaveAttribute('type', 'password');
    expect(password()).toHaveAttribute('autocomplete', 'new-password');
    expect(password()).toHaveAttribute('id', 'signup-password');
    expect(password()).toHaveAccessibleDescription('12 characters or more.');
    // The server validates, and its messages are the ones shown.
    expect(submit().closest('form')).toHaveAttribute('novalidate');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('sends exactly what was typed', async () => {
    render(<SignUpForm />);

    await userEvent.type(email(), 'ana@example.com');
    await userEvent.type(password(), '  spaces count  ');
    await userEvent.click(submit());

    expect(register).toHaveBeenCalledExactlyOnceWith('ana@example.com', '  spaces count  ');
  });

  it('submits with the Enter key', async () => {
    render(<SignUpForm />);

    await userEvent.type(email(), 'ana@example.com');
    await userEvent.type(password(), 'a long password{Enter}');

    expect(register).toHaveBeenCalledTimes(1);
  });

  it('offers the way to sign in, without submitting', async () => {
    const onSwitchToSignIn = vi.fn();
    render(<SignUpForm onSwitchToSignIn={onSwitchToSignIn} />);

    await userEvent.click(screen.getByRole('button', { name: 'Sign in instead' }));

    expect(onSwitchToSignIn).toHaveBeenCalledTimes(1);
    expect(register).not.toHaveBeenCalled();
  });

  it('shows no sign-in button when there is nowhere to switch to', () => {
    render(<SignUpForm />);

    expect(screen.queryByRole('button', { name: 'Sign in instead' })).not.toBeInTheDocument();
  });

  it('focuses the email field only when asked to', () => {
    const { unmount } = render(<SignUpForm />);
    expect(email()).not.toHaveFocus();
    unmount();

    render(<SignUpForm autoFocus />);
    expect(email()).toHaveFocus();
  });

  it('shows each refusal next to its field and focuses the first one', async () => {
    register.mockRejectedValue(
      refusal([
        { field: 'password', message: 'Enter your password.' },
        { field: 'email', message: 'Enter a valid email address.' },
      ]),
    );
    render(<SignUpForm />);

    await userEvent.click(submit());

    await vi.waitFor(() => expect(email()).toHaveFocus());
    expect(email()).toHaveAttribute('aria-invalid', 'true');
    expect(errorOf(email())).toHaveTextContent('Enter a valid email address.');
    expect(password()).toHaveAttribute('aria-invalid', 'true');
    expect(errorOf(password())).toHaveTextContent('Enter your password.');
    // Only the two field messages: no second, general alert.
    expect(screen.getAllByRole('alert')).toHaveLength(2);
  });

  it('focuses the password when it is the only refused field', async () => {
    register.mockRejectedValue(
      new AuthError({
        code: 'WEAK_PASSWORD',
        message: 'Choose a different password.',
        fieldErrors: [{ field: 'password', message: 'Use at least 12 characters.' }],
      }),
    );
    render(<SignUpForm />);

    await fillAndSubmit();

    await vi.waitFor(() => expect(password()).toHaveFocus());
    expect(errorOf(password())).toHaveTextContent('Use at least 12 characters.');
    // The hint stays part of the description.
    expect(password()).toHaveAccessibleDescription('12 characters or more. Use at least 12 characters.');
    expect(email()).not.toHaveAttribute('aria-invalid', 'true');
    expect(errorOf(email())).toBeUndefined();
    // What was typed is kept, so it can be corrected.
    expect(email()).toHaveValue('ana@example.com');
    expect(password()).toHaveValue('a long password');
  });

  it('shows a refusal that names no field as an alert for the form', async () => {
    register.mockRejectedValue(
      new AuthError({ code: 'EMAIL_UNAVAILABLE', message: "We couldn't create an account with this email." }),
    );
    render(<SignUpForm />);

    await fillAndSubmit();

    expect(await screen.findByRole('alert')).toHaveTextContent("We couldn't create an account with this email.");
    expect(email()).not.toHaveAttribute('aria-invalid', 'true');
    expect(password()).not.toHaveAttribute('aria-invalid', 'true');
  });

  it('shows the fixed message for an unexpected failure', async () => {
    register.mockRejectedValue(new Error('internal detail'));
    render(<SignUpForm />);

    await fillAndSubmit();

    expect(await screen.findByRole('alert')).toHaveTextContent(FALLBACK_MESSAGES.INTERNAL_ERROR);
    expect(screen.queryByText(/internal detail/)).not.toBeInTheDocument();
  });

  it('disables the button while the account is being created, so it is sent once', async () => {
    let finish!: () => void;
    register.mockReturnValue(
      new Promise<void>((resolve) => {
        finish = resolve;
      }),
    );
    render(<SignUpForm />);

    await fillAndSubmit();

    expect(submit()).toBeDisabled();
    await userEvent.type(password(), '{Enter}');
    expect(register).toHaveBeenCalledTimes(1);

    finish();
    await vi.waitFor(() => expect(submit()).toBeEnabled());
  });

  it('clears the earlier refusal when trying again', async () => {
    register
      .mockRejectedValueOnce(refusal([{ field: 'email', message: 'Enter a valid email address.' }]))
      .mockReturnValueOnce(new Promise<void>(() => undefined));
    render(<SignUpForm />);
    await fillAndSubmit();
    await screen.findByRole('alert');

    await userEvent.click(submit());

    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(email()).not.toHaveAttribute('aria-invalid', 'true');
  });
});
