import type { CSSProperties } from 'react';
import { Link } from 'react-router';
import { Card, CardHeader } from '@/components/Card';
import { formatCoverage, formatDay } from '@/lib/format';
import { describeMissing, estimatedAt } from './describe-overview';
import type { MarketEstimates } from './overview-data';

const RADIUS = 42;
/** Of the half circle. */
const LENGTH = Math.PI * RADIUS;
/** The round ends reach half a stroke further, so parts need this much room to be told apart. */
const STROKE = 8;
const GAP = STROKE + 2.5;

/** How many funds are estimated to be up and down. The counts are in words too. */
export function DirectionGauge({ estimates }: { estimates: MarketEstimates }) {
  const { funds, basis } = estimates;
  const estimated = funds.up + funds.down + funds.unchanged;
  const parts = [
    { label: 'up', count: funds.up, color: 'var(--fp-gain)' },
    { label: 'unchanged', count: funds.unchanged, color: 'var(--fp-control)' },
    { label: 'down', count: funds.down, color: 'var(--fp-loss)' },
  ].filter(({ label, count }) => count > 0 || label !== 'unchanged');
  const missing = describeMissing(estimates);
  return (
    <Card className="flex h-full flex-col">
      <CardHeader
        title="Up or down"
        description={`Equity funds, estimated at ${estimatedAt(basis)}`}
      />
      {estimated === 0 ? (
        <p className="text-muted">No fund can be counted, because every estimate is withheld.</p>
      ) : (
        <div className="my-auto grid justify-items-center gap-3 py-3">
          <div className="relative w-full max-w-72">
            <Arcs parts={parts.filter(({ count }) => count > 0)} total={estimated} />
            <p className="absolute inset-x-0 bottom-0 text-center">
              <span className="block text-figure font-bold tracking-tight">{funds.up}</span>
              <span className="text-muted">
                of {estimated} {estimated === 1 ? 'fund' : 'funds'} up
              </span>
            </p>
          </div>
          <ul className="flex w-full max-w-72 flex-wrap justify-between gap-x-4 gap-y-1">
            {parts.map(({ label, count, color }) => (
              <li key={label} className="flex items-center gap-2 font-semibold">
                <span className="size-2.5 rounded-full" style={{ background: color }} aria-hidden />
                {count} {label}
              </li>
            ))}
          </ul>
        </div>
      )}
      <div className="grid gap-1.5 border-t border-line pt-3 text-note text-muted">
        {basis.lowestCoveragePercent && basis.medianCoveragePercent && (
          <p>
            Prices cover {formatCoverage(basis.medianCoveragePercent)} of the shares of the median
            fund, and at least {formatCoverage(basis.lowestCoveragePercent)} of every fund.
          </p>
        )}
        {basis.oldestPortfolioDate && basis.newestPortfolioDate && (
          <p>
            Portfolios are from{' '}
            {basis.oldestPortfolioDate === basis.newestPortfolioDate
              ? formatDay(basis.newestPortfolioDate)
              : `${formatDay(basis.oldestPortfolioDate)} to ${formatDay(basis.newestPortfolioDate)}`}
            .
          </p>
        )}
        {missing && <p>{missing}</p>}
        <p>
          <Link to="/inav" className="font-semibold text-ink underline">
            See the estimate of every fund
          </Link>
        </p>
      </div>
    </Card>
  );
}

function Arcs({
  parts,
  total,
}: {
  parts: readonly { label: string; count: number; color: string }[];
  total: number;
}) {
  const room = LENGTH - GAP * (parts.length - 1);
  const lengths = parts.map(({ count }) => (count / total) * room);
  return (
    <svg viewBox="0 0 100 52" className="block w-full" aria-hidden>
      {parts.map(({ label, color }, index) => {
        const start = lengths.slice(0, index).reduce((sum, length) => sum + length + GAP, 0);
        return (
          <path
            key={label}
            className="gauge-part"
            d={`M ${50 - RADIUS} 47 A ${RADIUS} ${RADIUS} 0 0 1 ${50 + RADIUS} 47`}
            fill="none"
            stroke={color}
            strokeWidth={STROKE}
            strokeLinecap="round"
            // A tiny length still draws a dot, so a single fund stays visible.
            strokeDasharray={`${Math.max(0.01, lengths[index]!)} ${LENGTH * 2}`}
            strokeDashoffset={-start}
            style={{ '--row': index } as CSSProperties}
          />
        );
      })}
    </svg>
  );
}
