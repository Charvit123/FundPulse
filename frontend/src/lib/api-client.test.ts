import { describe, expect, it, vi } from 'vitest';
import { jsonResponse, stubFetch } from '@/test/render-app';
import { apiGet, ApiError } from './api-client';

const parse = (body: unknown) => body;

async function failure(promise: Promise<unknown>): Promise<ApiError> {
  const error: unknown = await promise.catch((caught: unknown) => caught);
  if (!(error instanceof ApiError)) throw new Error('Expected an ApiError');
  return error;
}

describe('apiGet', () => {
  it('builds the address, leaves out undefined parameters and sends no cookies', async () => {
    const fetchMock = stubFetch(() => jsonResponse({ ok: true }));
    await apiGet('/funds', { parse, params: { q: 'a & b', page: 0, amc: undefined } });
    expect(fetchMock).toHaveBeenCalledWith(
      '/api/v1/funds?q=a+%26+b&page=0',
      expect.objectContaining({ credentials: 'omit' }),
    );
  });

  it('keeps decimal strings exactly as sent', async () => {
    stubFetch(() => jsonResponse({ nav: '148.2100' }));
    await expect(apiGet('/x', { parse })).resolves.toEqual({ nav: '148.2100' });
  });

  it('reads the status, detail and waiting time of an error', async () => {
    stubFetch(() =>
      jsonResponse(
        { title: 'Too Many Requests', detail: 'Slow down' },
        { status: 429, headers: { 'Retry-After': '20' } },
      ),
    );
    const error = await failure(apiGet('/x', { parse }));
    expect(error).toMatchObject({
      kind: 'http',
      status: 429,
      detail: 'Slow down',
      retryAfterSeconds: 20,
    });
  });

  it('copes with an HTML error page', async () => {
    stubFetch(() => new Response('<h1>Bad gateway</h1>', { status: 502 }));
    expect(await failure(apiGet('/x', { parse }))).toMatchObject({ kind: 'http', status: 502 });
  });

  it('rejects a successful answer with the wrong content', async () => {
    stubFetch(() => new Response('<!doctype html>'));
    const strict = (body: unknown) => {
      if (body === undefined) throw new Error('No JSON');
      return body;
    };
    expect(await failure(apiGet('/x', { parse: strict }))).toMatchObject({
      kind: 'invalid-response',
    });
  });

  it('separates an unreachable server from a cancelled request', async () => {
    vi.stubGlobal('fetch', () => Promise.reject(new TypeError('Failed to fetch')));
    expect(await failure(apiGet('/x', { parse }))).toMatchObject({ kind: 'network' });

    const abort = new AbortController();
    abort.abort();
    await expect(apiGet('/x', { parse, signal: abort.signal })).rejects.toBeInstanceOf(TypeError);
  });
});
