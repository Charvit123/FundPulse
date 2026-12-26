import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { nearestPoint, splitAtGaps, weekdaysBetween } from './draw-chart';
import { LineChart } from './LineChart';

// jsdom has no canvas. The browser tests check the real drawing.
vi.mock('lightweight-charts', () => ({}));

const points = [
  { at: '2026-12-18', value: '10.50' },
  { at: '2026-12-21', value: '11' },
  { at: '2026-12-24', value: '12.3456' },
];

describe('gaps in a chart', () => {
  it('joins days across weekends and holidays, and nothing longer', () => {
    const days = ['2026-12-18', '2026-12-21', '2026-12-27', '2027-01-03'];
    const parts = splitAtGaps(days.map((at) => ({ at, value: '1' })));
    expect(parts.map((part) => part.map(({ at }) => at))).toEqual([
      ['2026-12-18', '2026-12-21', '2026-12-27'],
      ['2027-01-03'],
    ]);
  });

  it('cuts where a value is known to be missing', () => {
    const parts = splitAtGaps([
      { at: '2026-12-24T05:00:00Z', value: '0.1' },
      { at: '2026-12-24T05:05:00Z', value: '0.2' },
      { at: '2026-12-24T05:15:00Z', value: '0.3', afterGap: true },
    ]);
    expect(parts.map((part) => part.length)).toEqual([2, 1]);
  });

  it('keeps room for the missing weekdays', () => {
    expect(weekdaysBetween('2026-12-24', '2026-12-29')).toEqual(['2026-12-25', '2026-12-28']);
    expect(weekdaysBetween('2026-12-24', '2026-12-25')).toEqual([]);
  });
});

describe('nearestPoint', () => {
  it.each([
    ['2026-12-01', 0],
    ['2026-12-19', 0],
    ['2026-12-20', 1],
    ['2026-12-24', 2],
    ['2026-12-31', 2],
  ])('finds the point for %s', (day, index) => {
    expect(nearestPoint(points, day)).toBe(index);
  });
});

it('finds the nearest time, which the chart gives in seconds', () => {
  const times = [
    { at: '2026-12-24T05:00:00Z', value: '0.1' },
    { at: '2026-12-24T05:10:00Z', value: '0.2' },
  ];
  expect(nearestPoint(times, Date.parse('2026-12-24T05:04:00Z') / 1000)).toBe(0);
  expect(nearestPoint(times, Date.parse('2026-12-24T05:06:00Z') / 1000)).toBe(1);
});

describe('LineChart', () => {
  const renderChart = () =>
    render(
      <LineChart
        label="Demo"
        points={points}
        formatValue={(value) => `₹${value}`}
        formatNumber={String}
        unit="Rupees"
      />,
    );

  it('shows the latest value exactly, and moves with the keyboard', () => {
    renderChart();
    const slider = screen.getByRole('slider', { name: 'Demo' });
    expect(slider).toHaveAttribute('aria-valuetext', '24 Dec 2026, ₹12.3456');
    fireEvent.keyDown(slider, { key: 'ArrowLeft' });
    expect(screen.getByText('₹11')).toBeVisible();
    fireEvent.keyDown(slider, { key: 'Home' });
    expect(slider).toHaveAttribute('aria-valuetext', '18 Dec 2026, ₹10.50');
    fireEvent.keyDown(slider, { key: 'ArrowLeft' });
    expect(slider).toHaveAttribute('aria-valuenow', '0');
    fireEvent.blur(slider);
    expect(screen.getByText('₹12.3456')).toBeVisible();
  });

  it('credits the chart library and points to the table when drawing fails', async () => {
    renderChart();
    expect(screen.getByRole('link', { name: 'tradingview.com' })).toBeVisible();
    expect(await screen.findByText(/The chart could not be drawn/)).toBeVisible();
  });
});
