import { formatDay } from '@/lib/format';

/** One sentence when all portfolios are from one day. Otherwise the dates are in the table of the funds. */
export function PortfolioDates({
  funds,
}: {
  funds: readonly { portfolio: { asOfDate: string } | string }[];
}) {
  const dates = new Set(
    funds.flatMap(({ portfolio }) => (typeof portfolio === 'string' ? [] : [portfolio.asOfDate])),
  );
  if (dates.size === 0) return null;
  const days = [...dates].sort().map(formatDay);
  return (
    <p className="font-semibold">
      {days.length === 1
        ? `From portfolios disclosed as of ${days[0]}.`
        : `From portfolios disclosed as of ${days.slice(0, -1).join(', ')} and ${days.at(-1)}.`}{' '}
      <span className="font-medium text-muted">
        These are not live positions, and the funds may have traded since.
      </span>
    </p>
  );
}
