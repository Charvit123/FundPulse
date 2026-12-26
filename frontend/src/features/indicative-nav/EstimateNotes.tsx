import { Card, CardHeader } from '@/components/Card';
import { formatPercent, formatWeight } from '@/lib/format';
import type { FundEstimate } from './estimate-data';

/** What the method assumes, with the size of each assumption for this fund. */
export function EstimateNotes({
  estimate,
}: {
  estimate: Exclude<FundEstimate, { status: 'UNAVAILABLE' }>;
}) {
  const { equityPercent, cashPercent, otherPercent, weightBasis } = estimate.basis;
  const assumed = 'assumedPercent' in estimate &&
    formatPercent(estimate.assumedPercent) !== '0.00%' && {
      total: formatPercent(estimate.changePercent),
      part: formatPercent(estimate.assumedPercent),
    };
  return (
    <Card>
      <CardHeader title="What this estimate leaves out" />
      <ul className="grid max-w-[86ch] list-disc gap-1.5 pl-5">
        <li>
          The portfolio is the last one disclosed. Anything the fund bought or sold since then is
          unknown.
        </li>
        {equityPercent && cashPercent && otherPercent && (
          <li>
            Only the {formatWeight(equityPercent)} in Indian shares moves. Cash and similar (
            {formatWeight(cashPercent)}) and other assets ({formatWeight(otherPercent)}) are assumed
            not to change.
          </li>
        )}
        {assumed && (
          <li>
            Of the {assumed.total} estimated, {assumed.part} is assumed for shares without a usable
            price.
          </li>
        )}
        {weightBasis && (
          <li>
            {weightBasis === 'UPDATED'
              ? 'The disclosed weights were adjusted for price changes up to the previous close.'
              : 'The weights are those of the portfolio date. They could not be adjusted for price changes since then.'}
          </li>
        )}
        <li>
          Fund expenses, money flowing in and out, and the fund’s own valuation rules are not
          included.
        </li>
        <li>FundPulse has not yet measured how close these estimates are to official NAVs.</li>
      </ul>
    </Card>
  );
}
