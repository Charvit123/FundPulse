import { useMemo, useState } from 'react';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { Card, CardHeader } from '@/components/Card';
import { daysOf } from '@/components/chart/days-of';
import { MultiLineChart, type NamedLine } from '@/components/chart/MultiLineChart';
import { ChoiceBar } from '@/components/ChoiceBar';
import { DataTable, type Column } from '@/components/DataTable';
import { Notice } from '@/components/Notice';
import { Pagination } from '@/components/Pagination';
import { ErrorState, UnavailableState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { LARGE_CHANGE } from '@/features/performance/describe-performance';
import { formatDay } from '@/lib/format';
import type { Growth } from './comparison-data';
import { growthPeriods, type GrowthPeriod } from './comparison-search';
import { colorToken, returnReasons, type PlacedFund } from './describe-comparison';
import { useGrowth } from './use-comparison';

const PAGE_SIZES = [25, 50, 100] as const;

interface GrowthCardProps {
  funds: readonly PlacedFund[];
  period: GrowthPeriod;
  onPeriodChange: (period: GrowthPeriod) => void;
}

/** What 100 rupees would have become in each fund, from one common start date. */
export function GrowthCard({ funds, period, onPeriodChange }: GrowthCardProps) {
  const { data, error, isPlaceholderData, refetch } = useGrowth(
    funds.map(({ schemeCode }) => schemeCode),
    period,
  );
  const range = data?.startDate && data.endDate && !isPlaceholderData;
  return (
    <Card>
      <CardHeader
        title="Growth of 100"
        description={
          range
            ? `Official NAV, ${formatDay(data.startDate!)} to ${formatDay(data.endDate!)}. Every fund starts at 100.`
            : 'From official NAVs. Every fund starts at 100 on the same date.'
        }
        aside={
          <ChoiceBar
            label="Period of the chart"
            choices={growthPeriods}
            value={period}
            onChange={onPeriodChange}
          />
        }
      />
      {!data || (error && isPlaceholderData) ? (
        error ? (
          <ErrorState error={error} onRetry={() => void refetch()} />
        ) : (
          <LoadingState label="growth chart" rows={6} />
        )
      ) : (
        <div className="grid grid-cols-1 gap-3.5" aria-busy={isPlaceholderData}>
          {error && (
            <Notice tone="warning" live title="The chart could not be refreshed">
              It may be out of date.
            </Notice>
          )}
          <GrowthLines growth={data} funds={funds} />
        </div>
      )}
    </Card>
  );
}

function GrowthLines({ growth, funds }: { growth: Growth; funds: readonly PlacedFund[] }) {
  const [asTable, setAsTable] = useState(false);
  // Changes only with the funds shown, so that the chart is not drawn again for nothing.
  const shownKey = funds.map(({ schemeCode, slot }) => `${slot} ${schemeCode}`).join();
  const lines = useMemo(
    () =>
      shownKey.split(',').flatMap((entry): NamedLine[] => {
        const [slot = '', schemeCode = ''] = entry.split(' ');
        const line = growth.lines.find((item) => item.schemeCode === schemeCode);
        const fund = funds.find((item) => item.schemeCode === schemeCode);
        return line && fund && line.points.length > 0
          ? [
              {
                id: schemeCode,
                name: fund.shortName,
                colorToken: colorToken(Number(slot)),
                points: line.points,
              },
            ]
          : [];
      }),
    // eslint-disable-next-line react-hooks/exhaustive-deps -- shownKey stands for the funds.
    [growth, shownKey],
  );
  const missing = funds.flatMap((fund) => {
    const reason = growth.lines.find((line) => line.schemeCode === fund.schemeCode)?.unavailable;
    return reason ? [{ fund, reason }] : [];
  });
  const hasLargeChange = growth.lines.some(
    ({ schemeCode, largeChange }) => largeChange && lines.some(({ id }) => id === schemeCode),
  );

  return (
    <>
      {lines.length === 0 ? (
        <UnavailableState
          title="No fund can be drawn for this period"
          description={
            missing.length === 0
              ? 'No official NAVs are available for these funds.'
              : 'The reason for each fund is below. A shorter period may work.'
          }
        />
      ) : (
        <>
          <Button variant="quiet" className="justify-self-end" onClick={() => setAsTable(!asTable)}>
            {asTable ? 'View as chart' : 'View as table'}
          </Button>
          {asTable ? (
            <GrowthTable lines={lines} />
          ) : (
            <MultiLineChart
              label="Growth of 100. Use the arrow keys to move between days."
              lines={lines}
              formatValue={(value) => Number(value).toFixed(2)}
              formatNumber={(value) => value.toFixed(0)}
            />
          )}
        </>
      )}
      {missing.length > 0 && (
        <ul className="text-note text-muted">
          {missing.map(({ fund, reason }) => (
            <li key={fund.schemeCode}>
              <span className="font-semibold">{fund.shortName}</span> is not in the chart:{' '}
              {returnReasons[reason]}.
            </li>
          ))}
        </ul>
      )}
      {hasLargeChange && (
        <p className="flex flex-wrap items-center gap-2 text-note text-muted">
          <Badge tone="warning">Large change</Badge> {LARGE_CHANGE}
        </p>
      )}
    </>
  );
}

function GrowthTable({ lines }: { lines: readonly NamedLine[] }) {
  const [page, setPage] = useState(1);
  const [size, setSize] = useState<number>(PAGE_SIZES[0]);
  const days = useMemo(() => daysOf(lines).reverse(), [lines]);
  const columns = useMemo(
    () => [
      { id: 'day', header: 'Date', cell: (day: string) => formatDay(day) },
      ...lines.map(({ id, name, points }): Column<string> => {
        const values = new Map(points.map(({ at, value }) => [at, value]));
        return {
          id,
          header: name,
          numeric: true,
          cell: (day) => {
            const value = values.get(day);
            return value ? (
              Number(value).toFixed(2)
            ) : (
              <span className="text-note text-muted">No NAV</span>
            );
          },
        };
      }),
    ],
    [lines],
  );
  const shownPage = Math.min(page, Math.ceil(days.length / size));
  return (
    <>
      <DataTable
        caption="Growth of 100 by day"
        columns={columns}
        rows={days.slice((shownPage - 1) * size, shownPage * size)}
        rowKey={(day) => day}
      />
      <Pagination
        page={shownPage}
        size={size}
        total={days.length}
        sizes={PAGE_SIZES}
        onPageChange={setPage}
        onSizeChange={(next) => {
          setSize(next);
          setPage(1);
        }}
      />
    </>
  );
}
