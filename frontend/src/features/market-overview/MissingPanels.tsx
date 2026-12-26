import { Lock } from 'lucide-react';
import { Card, CardHeader } from '@/components/Card';
import { NO_INDICES, noCategoriesTexts, noEstimatesTexts } from './describe-overview';
import type { MarketOverview } from './overview-data';

/** Names the figures that cannot be shown and says why. Nothing is put in their place. */
export function MissingPanels({ overview }: { overview: MarketOverview }) {
  const { estimates, categories, indices } = overview;
  const missing = [
    ...(typeof estimates === 'string'
      ? [{ title: 'Estimated movement today', reason: noEstimatesTexts[estimates] }]
      : []),
    ...(typeof categories === 'string'
      ? [{ title: 'Returns by category', reason: noCategoriesTexts[categories] }]
      : []),
    ...(indices.list.length === 0 ? [{ title: 'Market indices', reason: NO_INDICES }] : []),
  ];
  if (missing.length === 0) return null;
  return (
    <Card>
      <CardHeader title="Not available yet" />
      <ul className="grid gap-x-9 gap-y-4.5 desktop:auto-cols-fr desktop:grid-flow-col">
        {missing.map(({ title, reason }) => (
          <li key={title} className="flex gap-3">
            <span className="grid size-9 shrink-0 place-items-center rounded-item bg-chip text-muted">
              <Lock className="size-4" aria-hidden />
            </span>
            <div className="min-w-0">
              <p className="font-semibold">{title}</p>
              <p className="text-note text-muted">{reason}</p>
            </div>
          </li>
        ))}
      </ul>
    </Card>
  );
}
