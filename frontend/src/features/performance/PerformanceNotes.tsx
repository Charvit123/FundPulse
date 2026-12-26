import { Card, CardHeader } from '@/components/Card';
import { PAST_PERFORMANCE } from './describe-performance';

/** What the figures mean, what is missing from them, and how they are calculated. */
export function PerformanceNotes({ benchmarkName }: { benchmarkName: string | null }) {
  return (
    <Card>
      <CardHeader title="About these figures" />
      <div className="grid max-w-[92ch] gap-3.5">
        <p className="font-semibold">{PAST_PERFORMANCE}</p>
        <section>
          <h3 className="font-semibold">Benchmark</h3>
          <p className="text-muted">
            {benchmarkName
              ? `The fund's stated benchmark is ${benchmarkName}. `
              : 'No source has stated a benchmark for this fund. '}
            No comparison is shown, because FundPulse has no licence for index data. These figures
            alone do not say whether the fund did better or worse than its market.
          </p>
        </section>
        <section>
          <h3 className="font-semibold">How it is calculated</h3>
          <ul className="list-disc pl-5 text-muted">
            <li>Whole period: last NAV ÷ first NAV − 1.</li>
            <li>
              Per year (CAGR), only for periods over one year: (last NAV ÷ first NAV) to the power
              of 365 ÷ days, − 1.
            </li>
            <li>
              A period starts on the same date in the earlier month or year. If that day has no NAV,
              the one before it is used, from at most 5 days earlier. Otherwise nothing is shown.
            </li>
            <li>
              A Growth option pays nothing out, so its NAV holds the whole return after the
              fund&apos;s expenses. Exit loads and taxes are not included.
            </li>
          </ul>
        </section>
      </div>
    </Card>
  );
}
