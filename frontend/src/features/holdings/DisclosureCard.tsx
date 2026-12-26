import { ExternalLink } from 'lucide-react';
import type { ReactNode } from 'react';
import { Badge } from '@/components/Badge';
import { Card, CardHeader } from '@/components/Card';
import { SelectField } from '@/components/Field';
import { Notice } from '@/components/Notice';
import { formatDay, formatIstDate, formatWeight } from '@/lib/format';
import type { Disclosure, Portfolio } from './holdings-data';

/** Portfolios are monthly, so one older than this has probably been followed by a newer one. */
const OLD_AFTER_DAYS = 35;

interface DisclosureCardProps {
  portfolio: Portfolio;
  disclosure: Disclosure;
  /** Newest first. Empty while they load. */
  dates: readonly string[];
  /** Undefined for the latest. */
  onDateChange: (asOf: string | undefined) => void;
}

/** Which day the holdings are from, and where they come from. */
export function DisclosureCard({
  portfolio,
  disclosure,
  dates,
  onDateChange,
}: DisclosureCardProps) {
  const { latestAsOfDate, ageDays, overdue, summary, sources } = portfolio;
  const isLatest = disclosure.asOfDate === latestAsOfDate;
  const options = dates.includes(disclosure.asOfDate) ? dates : [disclosure.asOfDate];
  const total = summary?.totalPercent ?? disclosure.statedTotalPercent;

  return (
    <>
      <Card>
        <CardHeader
          title={`Portfolio disclosed as of ${formatDay(disclosure.asOfDate)}`}
          description="Published by the fund house for that day. These are not live positions, and the fund may have traded since."
          aside={
            ageDays !== null && (
              <Badge tone={isLatest && ageDays > OLD_AFTER_DAYS ? 'warning' : 'quiet'}>
                {ageDays === 1 ? '1 day old' : `${ageDays} days old`}
              </Badge>
            )
          }
        />
        <div className="flex flex-wrap items-end gap-x-8 gap-y-4">
          <SelectField
            className="w-full tablet:w-60"
            label="Portfolio date"
            value={disclosure.asOfDate}
            onChange={({ target }) =>
              onDateChange(target.value === latestAsOfDate ? undefined : target.value)
            }
            options={options.map((day) => ({
              value: day,
              label: day === latestAsOfDate ? `${formatDay(day)} (latest)` : formatDay(day),
            }))}
          />
          <dl className="flex flex-wrap gap-x-8 gap-y-3">
            <Fact label="Holdings">{disclosure.holdingCount}</Fact>
            <Fact label="Total weight">{total ? formatWeight(total) : 'Not stated'}</Fact>
            <Fact label="Published">
              {disclosure.publishedOn ? formatDay(disclosure.publishedOn) : 'Not known'}
            </Fact>
            <Fact label="Received">{formatIstDate(disclosure.receivedAt)}</Fact>
          </dl>
        </div>
        <p className="mt-4 text-note text-muted">
          {sources.join('. ')}
          {disclosure.sourceUrl && (
            <>
              {'. '}
              <a
                href={disclosure.sourceUrl}
                target="_blank"
                rel="noreferrer"
                className="inline-flex min-h-6 items-center gap-1 font-semibold text-ink underline"
              >
                Where the file was published
                <ExternalLink className="size-3.5" aria-hidden />
                <span className="sr-only">(opens in a new tab)</span>
              </a>
            </>
          )}
        </p>
        {disclosure.revised && (
          <p className="mt-2 text-note text-muted">
            The figures of this day changed after FundPulse first received them. This is the newest
            version.
          </p>
        )}
      </Card>
      {!isLatest && latestAsOfDate && (
        <Notice
          live
          title={`You are viewing the portfolio of ${formatDay(disclosure.asOfDate)}. The latest is ${formatDay(latestAsOfDate)}.`}
        />
      )}
      {isLatest && overdue && (
        <Notice tone="warning" title="A newer portfolio should be available by now">
          FundPulse has not received it. The holdings below may differ from the latest published
          ones.
        </Notice>
      )}
    </>
  );
}

function Fact({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div>
      <dt className="text-note text-muted">{label}</dt>
      <dd className="font-semibold">{children}</dd>
    </div>
  );
}
