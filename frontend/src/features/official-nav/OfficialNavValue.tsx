import { Badge } from '@/components/Badge';
import { formatDay } from '@/lib/format';
import type { OfficialNav } from './nav-data';

/** An official NAV with the day it applies to. The published digits are shown unchanged. */
export function OfficialNavValue({ nav }: { nav: OfficialNav }) {
  return (
    <div>
      <p className="text-figure font-semibold tracking-tight">₹{nav.value}</p>
      <p className="mt-1 flex flex-wrap items-center gap-2">
        <span>
          Per unit, for <time dateTime={nav.navDate}>{formatDay(nav.navDate)}</time>
        </span>
        {nav.corrected && <Badge tone="outline">Corrected by the source</Badge>}
      </p>
    </div>
  );
}
