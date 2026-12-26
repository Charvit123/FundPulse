import { Badge } from '@/components/Badge';
import { Card } from '@/components/Card';
import { dataAges } from './describe-overview';
import type { MarketOverview } from './overview-data';

/** How old each kind of data is, in large type because it decides how to read everything else. */
export function DataAges({ overview }: { overview: MarketOverview }) {
  return (
    <Card>
      <h2 className="sr-only">How old the data is</h2>
      <dl className="grid grid-cols-2 gap-x-6 gap-y-4.5 desktop:grid-cols-4">
        {dataAges(overview).map(({ label, age, detail, late }) => (
          <div key={label} className="min-w-0">
            <dt className="text-note text-muted">{label}</dt>
            <dd>
              <span className="block text-title font-bold tracking-tight">{age}</span>
              <span className="block text-note text-muted">{detail}</span>
              {late && (
                <span className="mt-1.5 inline-block">
                  <Badge tone="warning">Older than expected</Badge>
                </span>
              )}
            </dd>
          </div>
        ))}
      </dl>
    </Card>
  );
}
