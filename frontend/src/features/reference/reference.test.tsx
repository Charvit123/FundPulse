import { screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ESTIMATE_DISCLAIMER } from '@/components/EstimateDisclaimer';
import { config } from '@/lib/env';
import { demoBody } from '@/test/fixtures';
import { jsonResponse, renderApp } from '@/test/render-app';

const original = { ...config };

beforeEach(() => {
  vi.stubGlobal('fetch', (input: string) => Promise.resolve(jsonResponse(demoBody(input))));
});
afterEach(() => {
  Object.assign(config, original);
});

const open = async (path: string, name: string) => {
  renderApp(path);
  await screen.findByRole('heading', { level: 1, name });
  expect(screen.queryByText('This page is not built yet')).not.toBeInTheDocument();
};

describe('pages about the data', () => {
  it('says what FundPulse is not, with the exact text about estimates and the risk warning', async () => {
    await open('/disclaimer', 'Disclaimer');
    expect(screen.getByText(ESTIMATE_DISCLAIMER)).toBeVisible();
    expect(screen.getAllByText(/subject to market risks/).length).toBeGreaterThan(0);
    expect(screen.getByText(/does not claim to be registered with/)).toBeVisible();
  });

  it.each(['/disclaimer', '/privacy'])('names the operator on %s', async (path) => {
    Object.assign(config, { operatorName: 'Example Operator', contactEmail: 'help@example.test' });
    renderApp(path);
    expect(await screen.findByText('FundPulse is operated by Example Operator.')).toBeVisible();
    expect(screen.getByRole('link', { name: 'help@example.test' })).toHaveAttribute(
      'href',
      'mailto:help@example.test',
    );
  });

  it('says so when there is no operator yet', async () => {
    Object.assign(config, { operatorName: undefined, contactEmail: undefined });
    await open('/privacy', 'Privacy');
    expect(screen.getByText(/has no public operator/)).toBeVisible();
  });

  it('explains every method, with the text about estimates', async () => {
    await open('/methodology', 'Methodology');
    for (const method of ['EQ-1', 'PERF-1', 'RISK-1', 'PORT-2', 'SECT-1']) {
      expect(screen.getByRole('heading', { level: 2, name: new RegExp(method) })).toBeVisible();
    }
    expect(screen.getByText(ESTIMATE_DISCLAIMER)).toBeVisible();
  });

  it('explains the sources', async () => {
    await open('/data-sources', 'Data sources');
    expect(screen.getByText('Portfolios')).toBeVisible();
  });
});
