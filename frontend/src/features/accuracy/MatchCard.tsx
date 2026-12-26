import { Card, CardHeader } from '@/components/Card';
import { formatDay, formatPercent } from '@/lib/format';
import type { DayResult, NavComparison } from './accuracy-data';

/** Round steps in percent for the ends of both axes. */
const STEPS = [0.1, 0.2, 0.5, 1, 2, 5, 10, 20];

interface MatchCardProps {
  results: readonly DayResult[];
}

/** Each compared day as a dot. Both axes have the same scale, so a perfect estimate lies on the diagonal. */
export function MatchCard({ results }: MatchCardProps) {
  const days = results.flatMap(({ date, comparison }) =>
    comparison ? [{ date, comparison }] : [],
  );
  if (days.length === 0) return null;
  const largest = Math.max(
    ...days.flatMap(({ comparison }) => [
      Math.abs(Number(comparison.officialChange)),
      Math.abs(Number(comparison.estimatedChange)),
    ]),
  );
  const end = STEPS.find((step) => step >= largest) ?? Math.ceil(largest);
  const place = (change: string) => 50 + (Number(change) / end) * 48;
  return (
    <Card>
      <CardHeader
        title="Estimate and official change"
        description="Change since the previous official NAV. On the diagonal means a perfect match."
      />
      <figure className="mx-auto grid w-full max-w-105 gap-1.5">
        <p className="text-note font-semibold text-muted" aria-hidden>
          Estimate, above the diagonal is too high
        </p>
        <div className="relative aspect-square">
          <svg
            role="img"
            aria-label={`${days.length} days as dots, official change across and estimated change up. The table of days has the values.`}
            className="absolute inset-0 size-full overflow-visible"
          >
            <rect
              width="100%"
              height="100%"
              rx="8"
              className="fill-chip/40 stroke-line"
              strokeWidth="1"
            />
            <line x1="50%" x2="50%" y1="0" y2="100%" className="stroke-line" />
            <line x1="0" x2="100%" y1="50%" y2="50%" className="stroke-line" />
            <line
              x1="0"
              y1="100%"
              x2="100%"
              y2="0"
              className="stroke-muted"
              strokeWidth="1.5"
              strokeDasharray="5 4"
            />
            {days.map(({ date, comparison }) => (
              <circle
                key={date}
                cx={`${place(comparison.officialChange)}%`}
                cy={`${100 - place(comparison.estimatedChange)}%`}
                r="4.5"
                className="fill-series-1 stroke-card"
                strokeWidth="1.5"
              >
                <title>{describeDot(date, comparison)}</title>
              </circle>
            ))}
          </svg>
        </div>
        <div className="flex justify-between text-note text-muted" aria-hidden>
          <span>{formatPercent(String(-end))}</span>
          <span>0%</span>
          <span>{formatPercent(String(end))}</span>
        </div>
        <p className="text-right text-note font-semibold text-muted" aria-hidden>
          Official change, same scale
        </p>
      </figure>
    </Card>
  );
}

const describeDot = (date: string, { officialChange, estimatedChange }: NavComparison) =>
  `${formatDay(date)}: official ${formatPercent(officialChange)}, estimate ${formatPercent(estimatedChange)}`;
