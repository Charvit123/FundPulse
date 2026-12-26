import { Card, CardHeader } from '@/components/Card';
import { EstimateDisclaimer } from '@/components/EstimateDisclaimer';
import type { AccuracyScope } from './accuracy-data';

interface AccuracyNotesProps {
  scope?: AccuracyScope;
}

/** How days are compared, and what such a comparison cannot say. */
export function AccuracyNotes({ scope }: AccuracyNotesProps) {
  return (
    <Card>
      <CardHeader
        title="What is compared, and what that cannot show"
        description={
          scope &&
          `Estimate method ${scope.estimateVersion}, comparison method ${scope.accuracyVersion}. Results of different versions are never combined.`
        }
      />
      <div className="grid max-w-[92ch] gap-3.5">
        <dl className="grid gap-3 [&_dd]:text-muted [&_dt]:font-semibold">
          <div>
            <dt>The two values</dt>
            <dd>
              The last estimate of a trading day beside the official NAV of the same plan and the
              same date. Both start from the official NAV of the trading day before.
            </dd>
          </div>
          <div>
            <dt>Time</dt>
            <dd>
              Normal trading ends at 15:30 IST. The estimate must have prices from the last 15
              minutes before that. The official NAV uses closing prices, which are set in an auction
              after 15:30. So the two never describe exactly the same moment.
            </dd>
          </div>
          <div>
            <dt>Error</dt>
            <dd>
              Estimate minus official NAV, in rupees and as a percentage of the official NAV. The
              sizes above leave out the direction. “No change” is the error of a forecast that the
              NAV stays where it was.
            </dd>
          </div>
          <div>
            <dt>A different valuation</dt>
            <dd>
              The fund house values the shares that the fund really holds on that day. It also
              counts expenses, income, money flowing in and out, and its own rules for shares
              without a fair price. The estimate knows only the last disclosed portfolio. An error
              is the sum of all these differences and does not show which one caused it.
            </dd>
          </div>
          <div>
            <dt>The past only</dt>
            <dd>
              Funds move together, so many funds on one day are little more evidence than one. A
              small error in the past does not limit the error on a day with large movements.
            </dd>
          </div>
        </dl>
        <EstimateDisclaimer className="text-muted" />
      </div>
    </Card>
  );
}
