import type { CSSProperties } from 'react';
import { Link } from 'react-router';
import { Card, CardHeader } from '@/components/Card';
import { formatPercent, formatWeight } from '@/lib/format';
import { estimatedAt } from './describe-overview';
import type { SectorMovement } from './overview-data';

const SHOWN = 6;

interface SectorTilesProps {
  sectors: readonly SectorMovement[];
  /** Prices behind the estimates go up to this time. */
  valuationAt: Date;
}

/** The estimated movement of the largest sectors. A stronger tint is a larger movement, and the number is there. */
export function SectorTiles({ sectors, valuationAt }: SectorTilesProps) {
  const shown = sectors
    .filter(({ changePercent }) => changePercent !== null)
    .slice(0, SHOWN)
    .map((sector) => ({ ...sector, change: sector.changePercent! }))
    .sort((a, b) => Number(b.change) - Number(a.change));
  const largest = Math.max(...shown.map(({ change }) => Math.abs(Number(change))));
  return (
    <Card>
      <CardHeader
        title="Sectors"
        description={`Estimated movement of the shares that these funds hold, at ${estimatedAt({ valuationAt })}`}
      />
      {shown.length === 0 ? (
        <p className="text-muted">Too few shares have both a sector and a usable price.</p>
      ) : (
        <ul className="grid grid-cols-2 gap-2.5 tablet:grid-cols-3" aria-label="Sectors">
          {shown.map(({ name, change, averageWeightPercent }) => (
            <li
              key={name}
              className="tint flex min-h-28 flex-col justify-between gap-2 rounded-tile p-3"
              data-falls={change.startsWith('-') || undefined}
              style={
                {
                  '--heat': largest > 0 ? (Math.abs(Number(change)) / largest).toFixed(3) : 0,
                } as CSSProperties
              }
            >
              <span>
                <span className="line-clamp-2 break-words" title={name}>
                  {name}
                </span>
                <span className="block text-note">
                  {formatWeight(averageWeightPercent)} of a fund
                </span>
              </span>
              <span className="text-movement font-bold">
                {formatPercent(change)} <span className="text-note font-semibold">est.</span>
              </span>
            </li>
          ))}
        </ul>
      )}
      <p className="mt-3.5 border-t border-line pt-3 text-note text-muted">
        The largest sectors by average weight.{' '}
        <Link to="/market#sectors" className="font-semibold text-ink underline">
          See every sector
        </Link>
      </p>
    </Card>
  );
}
