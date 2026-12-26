import { config } from './env';

const TIMEOUT_MS = 15_000;

export type ApiErrorKind = 'network' | 'timeout' | 'http' | 'invalid-response';

interface ApiErrorDetails {
  status?: number;
  /** Text written by the server for the reader (RFC 9457 `detail`). */
  detail?: string;
  retryAfterSeconds?: number;
  fieldErrors?: readonly FieldError[];
  cause?: unknown;
}

export interface FieldError {
  field: string;
  message: string;
}

export class ApiError extends Error {
  readonly kind: ApiErrorKind;
  readonly status?: number;
  readonly detail?: string;
  readonly retryAfterSeconds?: number;
  readonly fieldErrors: readonly FieldError[];

  constructor(kind: ApiErrorKind, message: string, details: ApiErrorDetails = {}) {
    super(message, { cause: details.cause });
    this.name = 'ApiError';
    this.kind = kind;
    this.status = details.status;
    this.detail = details.detail;
    this.retryAfterSeconds = details.retryAfterSeconds;
    this.fieldErrors = details.fieldErrors ?? [];
  }
}

export interface ApiGetOptions<T> {
  /** Checks the body and returns it typed. It must throw when a required field is missing. */
  parse: (body: unknown) => T;
  params?: Record<string, string | number | boolean | undefined>;
  signal?: AbortSignal;
}

/** For public endpoints. They are read-only and need no cookies. */
export const apiGet = <T>(path: `/${string}`, options: ApiGetOptions<T>): Promise<T> =>
  apiRequest(path, { method: 'GET', credentials: 'omit' }, options);

/** Public pages use {@link apiGet}. Only the admin pages send anything. */
export async function apiRequest<T>(
  path: `/${string}`,
  init: {
    method: string;
    credentials: RequestCredentials;
    headers?: Record<string, string>;
    body?: string;
  },
  options: ApiGetOptions<T>,
): Promise<T> {
  const name = `${init.method} ${path}`;
  const timeout = AbortSignal.timeout(TIMEOUT_MS);
  const signal = options.signal ? AbortSignal.any([options.signal, timeout]) : timeout;

  let response: Response;
  let body: unknown;
  try {
    response = await fetch(buildUrl(path, options.params), {
      ...init,
      headers: { Accept: 'application/json', ...init.headers },
      signal,
    });
    body = await readJson(response);
  } catch (cause) {
    // A cancelled request is not a failure. The caller has already moved on.
    if (options.signal?.aborted) throw cause;
    if (timeout.aborted) throw new ApiError('timeout', `${name} timed out`, { cause });
    throw new ApiError('network', `${name} could not reach the server`, { cause });
  }

  if (!response.ok) {
    throw new ApiError('http', `${name} returned ${response.status}`, {
      status: response.status,
      detail: readDetail(body),
      fieldErrors: readFieldErrors(body),
      retryAfterSeconds: readRetryAfter(response.headers.get('Retry-After')),
    });
  }

  try {
    return options.parse(body);
  } catch (cause) {
    throw new ApiError('invalid-response', `${name} returned an unexpected body`, { cause });
  }
}

function buildUrl(path: string, params: ApiGetOptions<unknown>['params'] = {}): string {
  const query = new URLSearchParams();
  for (const [name, value] of Object.entries(params)) {
    if (value !== undefined) query.set(name, String(value));
  }
  const text = query.toString();
  return `${config.apiBaseUrl}${path}${text ? `?${text}` : ''}`;
}

/** Undefined when the body is not JSON, such as an HTML error page from a proxy. */
async function readJson(response: Response): Promise<unknown> {
  const text = await response.text();
  try {
    return JSON.parse(text) as unknown;
  } catch {
    return undefined;
  }
}

function readDetail(body: unknown): string | undefined {
  if (typeof body !== 'object' || body === null || !('detail' in body)) return undefined;
  return typeof body.detail === 'string' ? body.detail : undefined;
}

function readFieldErrors(body: unknown): FieldError[] {
  if (typeof body !== 'object' || body === null || !('errors' in body)) return [];
  if (!Array.isArray(body.errors)) return [];
  return (body.errors as unknown[]).filter(
    (error): error is FieldError =>
      typeof error === 'object' &&
      error !== null &&
      'field' in error &&
      'message' in error &&
      typeof error.field === 'string' &&
      typeof error.message === 'string',
  );
}

function readRetryAfter(header: string | null): number | undefined {
  if (!header) return undefined;
  if (/^\d+$/.test(header)) return Number(header);
  const date = Date.parse(header);
  return Number.isNaN(date) ? undefined : Math.max(0, Math.ceil((date - Date.now()) / 1000));
}
