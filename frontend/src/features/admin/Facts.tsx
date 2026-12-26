import clsx from 'clsx';
import type { ReactNode } from 'react';
import { formatCount } from './describe-operations';

/** Names with their values. A missing value says so and is never blank or zero. */
export function Facts({
  facts,
  wide = false,
}: {
  facts: readonly (readonly [string, ReactNode])[];
  /** For a card over the full width. */
  wide?: boolean;
}) {
  return (
    <dl className={clsx('grid grid-cols-2 gap-x-6 gap-y-3', wide && 'desktop:grid-cols-4')}>
      {facts.map(([name, value]) => (
        <div key={name} className="min-w-0">
          <dt className="text-note text-muted">{name}</dt>
          <dd className="font-semibold break-words">
            {value ?? <span className="font-medium text-muted">Not available</span>}
          </dd>
        </div>
      ))}
    </dl>
  );
}

interface ShareProps {
  label: string;
  part: number;
  total: number;
  /** For example "plans". */
  unit: string;
}

/** How much of the expected data is there. It is rounded down, so 100% means all of it. */
export function Share({ label, part, total, unit }: ShareProps) {
  const percent = total > 0 ? Math.floor((part / total) * 100) : null;
  return (
    <div className="mb-4">
      <div className="mb-1.5 flex flex-wrap items-baseline justify-between gap-x-3">
        <p className="font-semibold">{label}</p>
        <p className="text-note text-muted">
          {percent === null
            ? `No ${unit} yet`
            : `${formatCount(part)} of ${formatCount(total)} ${unit}, ${percent}%`}
        </p>
      </div>
      <div className="h-2.5 overflow-hidden rounded-full bg-track" aria-hidden>
        <div className="h-full rounded-full bg-series-1" style={{ width: `${percent ?? 0}%` }} />
      </div>
    </div>
  );
}
