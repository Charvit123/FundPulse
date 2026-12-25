import { Badge, StatusBadge } from '@/components/Badge';
import { describeMarketStatus } from './market-status';
import { useMarketStatus } from './use-market-status';

/** Demo label, market session and price time. Shown in the header of every page. */
export function MarketStatusStrip() {
  const { data, isPending, isError, dataUpdatedAt, errorUpdatedAt } = useMarketStatus();

  if (!data) {
    return (
      <Strip>{isPending ? 'Checking the market status' : 'Market status is not available'}</Strip>
    );
  }

  // The time of the last answer, so that "today" is right on a page left open overnight.
  const now = new Date(Math.max(dataUpdatedAt, errorUpdatedAt));
  const { text, badge } = describeMarketStatus(data, now, isError);
  return (
    <Strip>
      {data.demo && <Badge tone="warning">Demo data, not real funds</Badge>}
      {badge && <StatusBadge status={badge} />}
      <span>{text}</span>
    </Strip>
  );
}

function Strip({ children }: { children: React.ReactNode }) {
  return (
    <div className="flex min-h-7 flex-wrap items-center gap-x-4 gap-y-1.5 text-note text-muted">
      {children}
    </div>
  );
}
