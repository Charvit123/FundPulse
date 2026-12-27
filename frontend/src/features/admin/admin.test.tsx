import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  adminBody,
  jobList,
  nobody,
  operator,
  overview,
  runningRun,
  viewer,
} from '@/test/admin-fixtures';
import { jsonResponse, renderApp } from '@/test/render-app';
import { parseOverview, parseRuns, parseSession } from './admin-data';
import { answerText, problemText } from './describe-operations';

type Answers = Record<string, () => Response>;

const refused = (status: number, body: Record<string, unknown> = {}) =>
  jsonResponse({ status, ...body }, { status });

/** @param answers by method and the end of the path, instead of the usual ones */
function stubAdmin(session: unknown = operator, answers: Answers = {}) {
  const fetchMock = vi.fn<typeof fetch>((input, init) => {
    const address = input as string;
    const name = `${init?.method} ${address.split('?')[0]!.split('/admin')[1]}`;
    return Promise.resolve(answers[name]?.() ?? jsonResponse(adminBody(address, session)));
  });
  vi.stubGlobal('fetch', fetchMock);
  const calls = () =>
    fetchMock.mock.calls.map(([input, init]) => ({
      name: `${init?.method} ${(input as string).split('/admin')[1]}`,
      init: init!,
      body: init?.body ? (JSON.parse(init.body as string) as unknown) : undefined,
    }));
  return { calls, sent: () => calls().filter(({ name }) => !name.startsWith('GET')) };
}

const heading = (name: string) => screen.findByRole('heading', { level: 1, name });

beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=csrf-value; path=/';
});
afterEach(() => {
  document.cookie = 'XSRF-TOKEN=; path=/; max-age=0';
});

describe('admin responses', () => {
  it('are refused with an unknown role or status', () => {
    expect(() => parseSession({ account: { ...operator.account, role: 'OWNER' } })).toThrow();
    const body = { data: [{ ...runningRun, status: 'LOST' }], page: { totalElements: 1 } };
    expect(() => parseRuns(body)).toThrow('Expected one of');
  });

  it('read an overview while prices are switched off', () => {
    const body = overview();
    body.prices.prices = null;
    expect(parseOverview(body).prices.state).toBeNull();
  });

  it('have words for codes of a newer server', () => {
    expect(problemText('SOME_NEW_PROBLEM')).toBe('Some new problem');
    expect(answerText({ result: 'SOMETHING_NEW', message: null })).toBe('Something new.');
  });
});

describe('sign-in', () => {
  it('stands in front of every page and asks for no data before it', async () => {
    const { calls } = stubAdmin(nobody);
    renderApp('/admin/jobs');
    await heading('Sign in');
    expect(calls().map(({ name }) => name)).toEqual(['GET /session']);
    expect(screen.queryByRole('navigation', { name: 'Operations' })).not.toBeInTheDocument();
    expect(document.querySelector('meta[name=robots]')).toHaveAttribute(
      'content',
      'noindex, nofollow',
    );
  });

  it('sends the values with the token of the page and then shows the page', async () => {
    const { sent } = stubAdmin(nobody, { 'POST /session': () => jsonResponse(operator) });
    renderApp('/admin/jobs');
    await userEvent.type(await screen.findByLabelText('Username'), 'test-operator');
    await userEvent.type(screen.getByLabelText('Password'), 'only for this test');
    await userEvent.type(screen.getByLabelText('One-time code'), '123 456');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    await heading('Jobs');
    expect(sent()[0]).toMatchObject({
      body: { username: 'test-operator', password: 'only for this test', code: '123456' },
      init: { credentials: 'same-origin', headers: { 'X-XSRF-TOKEN': 'csrf-value' } },
    });
  });

  it('does not say which value was wrong, and asks for a new code', async () => {
    stubAdmin(nobody, { 'POST /session': () => refused(401) });
    renderApp('/admin');
    await userEvent.type(await screen.findByLabelText('Username'), 'someone');
    await userEvent.type(screen.getByLabelText('Password'), 'only for this test');
    await userEvent.type(screen.getByLabelText('One-time code'), '123456');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('The sign-in was refused.');
    expect(screen.getByLabelText('One-time code')).toHaveValue('');
  });

  it('comes back when the server has ended the session', async () => {
    stubAdmin(operator, { 'GET /audit-log': () => refused(401) });
    renderApp('/admin/audit-log');
    await heading('Sign in');
  });

  it('comes back when a change finds the session ended', async () => {
    stubAdmin(operator, { 'POST /jobs/INDICATIVE_NAV/runs': () => refused(401) });
    renderApp('/admin/jobs');
    await userEvent.click(
      await screen.findByRole('button', { name: 'Run now: Indicative NAV estimates' }),
    );
    await heading('Sign in');
  });

  it('comes back after signing out', async () => {
    const { sent } = stubAdmin(operator, { 'DELETE /session': () => jsonResponse(nobody) });
    renderApp('/admin');
    await userEvent.click(await screen.findByRole('button', { name: 'Sign out' }));
    await heading('Sign in');
    expect(sent()[0]?.init.headers).toMatchObject({ 'X-XSRF-TOKEN': 'csrf-value' });
  });
});

describe('overview', () => {
  it('names the problems, and what is there and what is not', async () => {
    stubAdmin();
    renderApp('/admin');
    expect(await screen.findByText('4 things need attention')).toBeInTheDocument();
    expect(screen.getByText('450 of 500 plans, 90%')).toBeInTheDocument();
    // 1,989 of 2,000 is 99.45%, which must not look like all of them.
    expect(screen.getByText('1,989 of 2,000 stocks, 99%')).toBeInTheDocument();
    expect(screen.getByText('Low coverage')).toBeInTheDocument();
    expect(await screen.findByRole('heading', { name: 'Application' })).toBeInTheDocument();
  });

  it('keeps the metrics when the overview fails', async () => {
    stubAdmin(operator, { 'GET /overview': () => refused(400) });
    renderApp('/admin');
    expect(await screen.findByRole('alert')).toBeInTheDocument();
    expect(await screen.findByRole('heading', { name: 'Application' })).toBeInTheDocument();
  });
});

describe('jobs', () => {
  const row = async (name: RegExp) =>
    within(within(await screen.findByRole('table', { name: 'Jobs' })).getByRole('row', { name }));

  it('start at once and say what came of it', async () => {
    const { sent, calls } = stubAdmin(operator, {
      'POST /jobs/INDICATIVE_NAV/runs': () =>
        jsonResponse({ result: 'MARKET_CLOSED', runId: null, message: null }),
    });
    renderApp('/admin/jobs');
    await userEvent.click(
      await screen.findByRole('button', { name: 'Run now: Indicative NAV estimates' }),
    );
    expect(
      await screen.findByText('Nothing was started, because the market is closed.'),
    ).toBeInTheDocument();
    expect(sent()[0]?.body).toEqual({});
    await waitFor(() => expect(calls().filter(({ name }) => name === 'GET /jobs')).toHaveLength(2));
  });

  it('name the job for fund data and explain why it did not start', async () => {
    const message = 'Everything that should be there by now is stored.';
    stubAdmin(operator, {
      'POST /jobs/FUND_DATA/runs': () =>
        jsonResponse({ result: 'NOTHING_TO_DO', runId: null, message }),
    });
    renderApp('/admin/jobs');
    await userEvent.click(
      await screen.findByRole('button', { name: 'Run now: Fund list, NAVs and portfolios' }),
    );
    expect(await screen.findByText(message)).toBeInTheDocument();
  });

  it('take days, and show which one the server refused', async () => {
    const { sent } = stubAdmin(operator, {
      'POST /jobs/DAILY_STOCK_PRICES/runs': () =>
        refused(400, { errors: [{ field: 'to', message: 'must not be in the future' }] }),
    });
    renderApp('/admin/jobs');
    await userEvent.selectOptions(await screen.findByLabelText('Job to run'), 'DAILY_STOCK_PRICES');
    await userEvent.type(screen.getByLabelText('First day'), '2026-12-21');
    await userEvent.type(screen.getByLabelText('Last day'), '2026-12-30');
    await userEvent.click(screen.getByRole('button', { name: 'Run' }));
    expect(await screen.findByText('Last day must not be in the future.')).toBeInTheDocument();
    expect(sent()[0]?.body).toEqual({ from: '2026-12-21', to: '2026-12-30' });
  });

  it('are paused with a reason and resumed without one', async () => {
    const { sent } = stubAdmin(operator, {
      'PUT /jobs/STOCK_PRICES/schedule': () => jsonResponse(jobList()),
      'PUT /jobs/OFFICIAL_NAV/schedule': () => jsonResponse(jobList()),
    });
    HTMLDialogElement.prototype.showModal = vi.fn(function (this: HTMLDialogElement) {
      this.open = true;
    });
    HTMLDialogElement.prototype.close = vi.fn();
    renderApp('/admin/jobs');
    await userEvent.click(
      await screen.findByRole('button', { name: 'Pause: Stock prices during the day' }),
    );
    const confirm = screen.getByRole('button', { name: 'Pause' });
    expect(confirm).toBeDisabled();
    await userEvent.type(screen.getByLabelText('Reason'), 'Contract');
    await userEvent.click(confirm);
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    await userEvent.click(screen.getByRole('button', { name: 'Resume: Official NAVs' }));
    await waitFor(() => expect(sent()).toHaveLength(2));
    expect(sent().map(({ body }) => body)).toEqual([
      { paused: true, reason: 'Contract' },
      { paused: false, reason: null },
    ]);
  });

  it('can be run again after a failure, unless they need a file', async () => {
    stubAdmin();
    renderApp('/admin/jobs');
    expect(await screen.findAllByRole('button', { name: /^Run again/ })).toHaveLength(1);
  });

  it('cannot be started while they run', async () => {
    stubAdmin(operator, { 'GET /jobs': () => jsonResponse(jobList(runningRun)) });
    renderApp('/admin/jobs');
    expect(
      await screen.findByRole('button', { name: 'Run now: Estimates against official NAVs' }),
    ).toBeDisabled();
  });

  it('have no controls for a viewer', async () => {
    stubAdmin(viewer);
    renderApp('/admin/jobs');
    expect((await row(/^Official NAVs/)).getByText('Paused')).toBeVisible();
    expect(screen.queryByRole('button', { name: /Run|Pause|Resume/ })).not.toBeInTheDocument();
    expect(screen.queryByText('Run for chosen days')).not.toBeInTheDocument();
  });

  it('keep the filter of the runs in the address', async () => {
    const { calls } = stubAdmin();
    const router = renderApp('/admin/jobs?page=2');
    await userEvent.selectOptions(await screen.findByLabelText('Status'), 'FAILED');
    expect(router.state.location.search).toBe('?status=FAILED');
    await waitFor(() =>
      expect(calls().map(({ name }) => name)).toContain('GET /runs?status=FAILED&page=0&size=25'),
    );
  });
});

describe('rejected data', () => {
  it('can be read again after the cause is repaired', async () => {
    const { sent } = stubAdmin(operator, {
      'POST /portfolio-files/7/runs': () =>
        jsonResponse({ result: 'SUCCEEDED', runId: 50, message: null }),
    });
    renderApp('/admin/rejected-data');
    expect(await screen.findByText('Unknown security')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Portfolio files' }));
    await userEvent.click(
      await screen.findByRole('button', { name: 'Read file again: demo-portfolio-november.xlsx' }),
    );
    expect(await screen.findByText('The run succeeded.')).toBeInTheDocument();
    expect(sent()).toHaveLength(1);
  });
});

describe('data sources', () => {
  it('show whether a setting is there, and offer no change of invented data', async () => {
    stubAdmin();
    renderApp('/admin/providers');
    expect(await screen.findByText('Still the example text')).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: /^Change recorded rights/ })).toHaveLength(1);
  });

  it('record rights only after a confirmation', async () => {
    const { sent } = stubAdmin(operator, {
      'PUT /providers/DEMO_NAVS/rights': () => refused(403),
    });
    HTMLDialogElement.prototype.showModal = vi.fn(function (this: HTMLDialogElement) {
      this.open = true;
    });
    HTMLDialogElement.prototype.close = vi.fn();
    renderApp('/admin/providers');
    await userEvent.click(await screen.findByRole('button', { name: /^Change recorded rights/ }));
    await userEvent.click(screen.getByRole('checkbox', { name: /^Display/ }));
    const save = screen.getByRole('button', { name: 'Save rights' });
    expect(save).toBeDisabled();
    await userEvent.click(screen.getByRole('checkbox', { name: /I have read the evidence/ }));
    await userEvent.click(save);
    expect(await screen.findByRole('alert')).toHaveTextContent('Your account may not do this.');
    expect(sent()[0]?.body).toEqual({
      rights: ['STORE', 'DISPLAY'],
      rightsEndOn: null,
      evidenceUrl: 'https://example.com/permission',
    });
  });
});

describe('audit log', () => {
  it('says who did what', async () => {
    stubAdmin(viewer);
    renderApp('/admin/audit-log');
    const table = within(await screen.findByRole('table', { name: /^Audit log/ }));
    expect(table.getByText('24 Dec 2026, 14:30 IST')).toBeInTheDocument();
    expect(table.getByText('Access token')).toBeInTheDocument();
    expect(table.getByText(/"runId": 41/)).toBeInTheDocument();
  });
});

it('no public page links to the admin pages', async () => {
  vi.stubGlobal(
    'fetch',
    vi.fn<typeof fetch>(() => Promise.resolve(refused(404))),
  );
  renderApp('/nothing-here');
  await heading('Page not found');
  expect(document.querySelector('a[href^="/admin"]')).toBeNull();
});
