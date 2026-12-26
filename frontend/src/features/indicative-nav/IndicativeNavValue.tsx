import { Badge } from '@/components/Badge';
import { ReturnValue } from '@/components/ReturnValue';
import { formatDay, formatRupees } from '@/lib/format';
import { onlyPercentTexts } from './describe-estimate';
import type { CalculatedEstimate } from './estimate-data';

/** Follows every estimated value, so that it cannot be read as an official one. */
export function Est() {
  return (
    <abbr title="estimate" className="text-note font-semibold text-muted no-underline">
      est.
    </abbr>
  );
}

/** The estimated movement, with the estimated rupee value below it. Only for an EstimateCard, which has the disclaimer. */
export function IndicativeNavValue({ estimate }: { estimate: CalculatedEstimate }) {
  const { basis, changePercent, rupees, onlyPercent } = estimate;
  return (
    <div>
      <p>
        <ReturnValue percent={changePercent} className="text-figure tracking-tight" /> <Est />
      </p>
      <p>Estimated movement on {formatDay(basis.tradeDate)}, since the previous close</p>
      {rupees ? (
        <p className="mt-2">
          <span className="text-metric font-semibold">{formatRupees(rupees.estimate)}</span> <Est />{' '}
          <span className="block text-note text-muted">
            Per unit, from the official NAV of ₹{rupees.officialNav} for{' '}
            {formatDay(rupees.officialNavDate)}
          </span>
        </p>
      ) : (
        <div className="mt-2 grid justify-items-start gap-1">
          <Badge tone="outline">Percentage only</Badge>
          {onlyPercent && (
            <p className="max-w-[65ch] text-note text-muted">{onlyPercentTexts[onlyPercent]}</p>
          )}
        </div>
      )}
    </div>
  );
}
