import { QueryClient } from '@tanstack/react-query';
import { ApiError } from './api-client';

const MAX_RETRIES = 2;
const DEFAULT_RATE_LIMIT_WAIT_SECONDS = 20;
const LONGEST_RATE_LIMIT_WAIT_SECONDS = 60;

export function shouldRetry(failureCount: number, error: unknown): boolean {
  if (!(error instanceof ApiError)) return false;
  if (error.kind === 'invalid-response') return false;
  if (error.status === 429) {
    const wait = error.retryAfterSeconds ?? DEFAULT_RATE_LIMIT_WAIT_SECONDS;
    return failureCount < 1 && wait <= LONGEST_RATE_LIMIT_WAIT_SECONDS;
  }
  if (error.status !== undefined && error.status < 500) return false;
  return failureCount < MAX_RETRIES;
}

export function retryDelay(attempt: number, error: unknown): number {
  if (error instanceof ApiError && error.status === 429) {
    return (error.retryAfterSeconds ?? DEFAULT_RATE_LIMIT_WAIT_SECONDS) * 1000;
  }
  return Math.min(1000 * 2 ** attempt, 10_000);
}

export function createQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: { queries: { staleTime: 30_000, retry: shouldRetry, retryDelay } },
  });
}
