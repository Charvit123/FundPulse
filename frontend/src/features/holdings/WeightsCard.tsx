import clsx from 'clsx';
import { useState } from 'react';
import { Button } from '@/components/Button';
import { Card, CardHeader } from '@/components/Card';
import { formatWeight } from '@/lib/format';

interface WeightRow {
  label: string;
  weightPercent: string;
  holdings: number;
}

interface WeightsCardProps {
  title: string;
  description: string;
  /** Largest first. */
  rows: readonly WeightRow[];
  /** Draws the bars against 100% instead of the largest weight. */
  ofWhole?: boolean;
}

const SHOWN = 10;

/** Weights as bars. The number is beside every bar, so the bar is decoration for screen readers. */
export function WeightsCard({ title, description, rows, ofWhole = false }: WeightsCardProps) {
  const [showsAll, setShowsAll] = useState(false);
  const longest = Math.max(
    ofWhole ? 100 : 0,
    ...rows.map((row) => Math.abs(Number(row.weightPercent))),
  );
  const shown = showsAll ? rows : rows.slice(0, SHOWN);

  return (
    <Card>
      <CardHeader title={title} description={description} />
      <ul className="grid gap-3">
        {shown.map(({ label, weightPercent, holdings }) => {
          const weight = Number(weightPercent);
          return (
            <li key={label}>
              <div className="flex items-baseline justify-between gap-3">
                <span className="min-w-0 break-words">
                  {label}{' '}
                  <span className="text-note text-muted">
                    {holdings === 1 ? '1 holding' : `${holdings} holdings`}
                  </span>
                </span>
                <span className="font-semibold">{formatWeight(weightPercent)}</span>
              </div>
              <div className="mt-1 h-2 rounded-full bg-track" aria-hidden>
                <div
                  className={clsx('h-full rounded-full', weight < 0 ? 'bg-muted' : 'bg-series-1')}
                  style={{ width: longest > 0 ? `${(Math.abs(weight) / longest) * 100}%` : 0 }}
                />
              </div>
            </li>
          );
        })}
      </ul>
      {rows.length > SHOWN && (
        <Button className="mt-4" variant="quiet" onClick={() => setShowsAll(!showsAll)}>
          {showsAll ? `Show the ${SHOWN} largest` : `Show all ${rows.length}`}
        </Button>
      )}
    </Card>
  );
}
