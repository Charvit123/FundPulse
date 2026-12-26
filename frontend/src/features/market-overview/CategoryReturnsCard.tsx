import type { CSSProperties } from 'react';
import { Link } from 'react-router';
import { Badge } from '@/components/Badge';
import { Card, CardHeader } from '@/components/Card';
import { ReturnValue } from '@/components/ReturnValue';
import { formatDay } from '@/lib/format';
import type { CategoryReturns } from './overview-data';

const SHOWN = 6;

interface CategoryReturnsCardProps {
  demo: boolean;
  endDate: string;
  categories: readonly CategoryReturns[];
}

/** One-year returns from official NAVs. White, because nothing in it is an estimate. */
export function CategoryReturnsCard({ demo, endDate, categories }: CategoryReturnsCardProps) {
  const known = categories.flatMap(({ code, name, periods, funds }) => {
    const year = periods.find(({ period }) => period === '1Y');
    return year?.medianPercent ? [{ code, name, funds, percent: year.medianPercent }] : [];
  });
  // The categories with the most funds, so that a high return is not what decides which ones appear.
  const shown = [...known]
    .sort((a, b) => b.funds - a.funds || a.name.localeCompare(b.name))
    .slice(0, SHOWN)
    .sort((a, b) => Number(b.percent) - Number(a.percent));
  const longest = Math.max(...shown.map(({ percent }) => Math.abs(Number(percent))));
  return (
    <Card>
      <CardHeader
        title="One-year return by category"
        description={`Past return of the median Direct Growth plan, to ${formatDay(endDate)}`}
        aside={
          <Badge tone={demo ? 'gold' : 'outline'}>
            {demo ? 'Demo data, not real returns' : 'From official NAV'}
          </Badge>
        }
      />
      {shown.length === 0 ? (
        <p className="text-muted">No category has a NAV history of one year yet.</p>
      ) : (
        <ul className="grid gap-3" aria-label="One-year return by category">
          {shown.map(({ code, name, percent }, index) => (
            <li
              key={code}
              className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-x-4 gap-y-1 tablet:grid-cols-[11rem_minmax(0,1fr)_5rem]"
            >
              <span className="min-w-0 break-words">{name}</span>
              <span
                className="h-2 overflow-hidden rounded-full bg-track max-tablet:order-last max-tablet:col-span-2"
                aria-hidden
              >
                <span
                  className="weight-bar return-bar block h-full rounded-full"
                  data-falls={percent.startsWith('-') || undefined}
                  style={
                    {
                      width: `${longest > 0 ? (Math.abs(Number(percent)) / longest) * 100 : 0}%`,
                      '--row': index,
                    } as CSSProperties
                  }
                />
              </span>
              <ReturnValue percent={percent} className="text-right" />
            </li>
          ))}
        </ul>
      )}
      <p className="mt-3.5 border-t border-line pt-3 text-note text-muted">
        {known.length > shown.length && `The ${SHOWN} categories with the most funds. `}
        <Link to="/market#categories" className="font-semibold text-ink underline">
          See every category and period
        </Link>
      </p>
    </Card>
  );
}
