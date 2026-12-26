import { Badge } from '@/components/Badge';
import { Card, CardHeader } from '@/components/Card';
import { Notice } from '@/components/Notice';
import { ErrorState, UnavailableState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { formatDay, formatIstDate, formatIstTime } from '@/lib/format';
import type { LatestNav } from './nav-data';
import { OfficialNavValue } from './OfficialNavValue';
import { useLatestNav } from './use-official-nav';

export function OfficialNavCard({ schemeCode }: { schemeCode: string }) {
  const { data, error, refetch } = useLatestNav(schemeCode);
  return (
    <Card>
      <CardHeader
        title="Official NAV"
        description="The latest NAV published for this plan. It is not an estimate."
        aside={data?.demo && <Badge tone="gold">Demo data, not a real NAV</Badge>}
      />
      {data ? (
        <Latest latest={data} refreshFailed={Boolean(error)} />
      ) : error ? (
        <ErrorState error={error} onRetry={() => void refetch()} />
      ) : (
        <LoadingState label="official NAV" />
      )}
    </Card>
  );
}

function Latest({ latest, refreshFailed }: { latest: LatestNav; refreshFailed: boolean }) {
  const { nav, late, expectedNavDate, sources } = latest;
  if (!nav) {
    return (
      <UnavailableState
        title="No official NAV is available"
        description="FundPulse has not received a NAV for this plan, or does not have permission to show it."
      />
    );
  }
  return (
    <div className="grid gap-3.5">
      <OfficialNavValue nav={nav} />
      {late && expectedNavDate && (
        <Notice tone="warning" title="This NAV is older than expected">
          The NAV for {formatDay(expectedNavDate)} should have arrived by now. Some funds publish
          later, and closed funds stop publishing.
        </Notice>
      )}
      {refreshFailed && (
        <Notice tone="warning" live title="The NAV could not be refreshed">
          It may be out of date.
        </Notice>
      )}
      <p className="text-note text-muted">
        {sources.join('. ')}. Received {formatIstDate(nav.receivedAt)},{' '}
        {formatIstTime(nav.receivedAt)}.
      </p>
    </div>
  );
}
