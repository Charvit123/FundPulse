export const chartPeriods = [
  { value: '1M', label: '1M', months: 1 },
  { value: '6M', label: '6M', months: 6 },
  { value: '1Y', label: '1Y', months: 12 },
  { value: '3Y', label: '3Y', months: 36 },
  { value: '5Y', label: '5Y', months: 60 },
  { value: '10Y', label: '10Y', months: 120 },
  { value: 'max', label: 'Max', months: null },
] as const;

export type ChartPeriod = (typeof chartPeriods)[number]['value'];

export const DEFAULT_CHART_PERIOD: ChartPeriod = '1Y';

/** The same day in an earlier month, or its last day when it is shorter. The backend uses the same rule. */
export function monthsBefore(day: string, months: number): string {
  const [year = 0, month = 1, date = 1] = day.split('-').map(Number);
  const lastOfMonth = new Date(Date.UTC(year, month - months, 0)).getUTCDate();
  return new Date(Date.UTC(year, month - 1 - months, Math.min(date, lastOfMonth)))
    .toISOString()
    .slice(0, 10);
}

/** The first day of the chart, or undefined for the whole history. */
export function chartStart(period: ChartPeriod, lastDay: string): string | undefined {
  const months = chartPeriods.find(({ value }) => value === period)?.months;
  return months ? monthsBefore(lastDay, months) : undefined;
}
