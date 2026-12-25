import { ApiError } from './api-client';

export interface ErrorText {
  title: string;
  description: string;
}

const FALLBACK = 'The rest of the page still works. Try again in a moment.';

/** Turns a failure into words for the reader. Technical details stay in the console. */
export function describeError(error: unknown): ErrorText {
  if (error instanceof ApiError) {
    if (error.kind === 'network') {
      return {
        title: 'FundPulse could not be reached',
        description: 'Check your internet connection, then try again.',
      };
    }
    if (error.kind === 'timeout') {
      return {
        title: 'This is taking too long',
        description: 'The server did not answer in time.',
      };
    }
    if (error.status === 404) {
      return { title: 'Nothing was found here', description: error.detail ?? 'Check the address.' };
    }
    if (error.status === 429) {
      return {
        title: 'Too many requests',
        description: error.retryAfterSeconds
          ? `Try again in ${error.retryAfterSeconds} seconds.`
          : 'Wait a moment, then try again.',
      };
    }
    if (error.status === 400) {
      return {
        title: 'This request was not accepted',
        description: error.detail ?? 'Check the filters, then try again.',
      };
    }
  }
  return { title: 'This section could not be loaded', description: FALLBACK };
}
