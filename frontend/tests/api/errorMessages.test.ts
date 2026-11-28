import { describe, expect, it } from 'vitest';
import { FALLBACK_MESSAGES } from '../../src/api/errorMessages';

describe('FALLBACK_MESSAGES', () => {
  // The same text as the backend's ChatErrorCode (feature 002).
  it.each([
    ['UNAUTHENTICATED', 'Your session has expired. Please sign in again.'],
    ['INVALID_CREDENTIALS', 'Email or password is incorrect'],
    [
      'EMAIL_UNAVAILABLE',
      "We couldn't create an account with this email. If you already have one, sign in, or contact support to reset your password.",
    ],
    ['WEAK_PASSWORD', 'Choose a different password.'],
    ['CSRF_INVALID', 'Something went wrong with your request. Please try again.'],
    [
      'CONVERSATION_NOT_FOUND',
      'This conversation is no longer available. Please start a new chat.',
    ],
  ])('has the fixed text for %s', (code, message) => {
    expect(FALLBACK_MESSAGES).toHaveProperty(code, message);
  });
});
