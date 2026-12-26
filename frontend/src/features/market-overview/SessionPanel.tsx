import clsx from 'clsx';
import { Card } from '@/components/Card';
import { formatDay, formatIstTime } from '@/lib/format';
import { describeHours, sessionTexts } from './describe-overview';
import type { MarketSession } from './overview-data';

/** Today's session of the cash market, and the next one. */
export function SessionPanel({ session, readAt }: { session: MarketSession; readAt: Date }) {
  const isOpen = session.state === 'OPEN' || session.state === 'CLOSING_AUCTION';
  return (
    <Card>
      <h2 className="sr-only">Market session</h2>
      <dl className="grid gap-x-6 gap-y-4.5 tablet:grid-cols-3">
        <div>
          <dt className="text-note text-muted">Stock market, {formatIstTime(readAt)}</dt>
          <dd className="flex items-center gap-2.5 font-serif text-metric font-semibold tracking-tight">
            <span
              className={clsx('size-3 rounded-full', isOpen ? 'bg-gain' : 'bg-control')}
              aria-hidden
            />
            {sessionTexts[session.state]}
          </dd>
        </div>
        <div>
          <dt className="text-note text-muted">Today, {formatDay(session.date)}</dt>
          <dd className="font-semibold">{describeHours(session)}</dd>
        </div>
        <div>
          <dt className="text-note text-muted">Next session</dt>
          <dd className="font-semibold">
            {session.next
              ? `${formatDay(session.next.date)}, ${formatIstTime(session.next.opensAt)}`
              : 'Not known yet'}
          </dd>
        </div>
      </dl>
    </Card>
  );
}
