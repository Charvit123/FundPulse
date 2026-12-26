import { formatCoverage, formatDay, formatIstDate, formatIstTime } from '@/lib/format';
import type { Contributions } from './contribution-data';

/** What the figures are based on. A contribution must not look like a trade of the fund manager. */
export function ContributionOrigin({ data: { estimate, sources } }: { data: Contributions }) {
  if (estimate.status === 'UNAVAILABLE') return null;
  const { portfolioDate, newestPriceAt, coveragePercent, freshness } = estimate.basis;
  return (
    <div className="grid max-w-[92ch] gap-1 text-note text-muted">
      {portfolioDate && (
        <p>
          These are estimates from the portfolio disclosed for {formatDay(portfolioDate)}
          {newestPriceAt &&
            ` and prices up to ${formatIstTime(newestPriceAt)}, ${formatIstDate(newestPriceAt)}`}
          . They do not show what the fund manager holds, buys or sells now.
        </p>
      )}
      {freshness === 'STALE' && (
        <p className="font-semibold text-ink">
          These prices are too old to say which shares move the fund now.
        </p>
      )}
      {coveragePercent && (
        <p>{formatCoverage(coveragePercent)} of the shares, by weight, have a usable price.</p>
      )}
      <p>{sources.join('. ')}</p>
    </div>
  );
}
