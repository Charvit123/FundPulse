import { Notice } from '@/components/Notice';
import { describeNotice, isSerious } from './describe-overview';
import type { OverviewNotice } from './overview-data';

/** Everything a reader should know about the quality of the data, in one place. */
export function OverviewNotices({ notices }: { notices: readonly OverviewNotice[] }) {
  if (notices.length === 0) return null;
  const serious = notices.some(isSerious);
  return (
    <Notice
      tone={serious ? 'warning' : 'information'}
      title={serious ? 'Read these figures with care' : 'About this data'}
    >
      <ul className="grid list-disc gap-0.5 pl-4.5">
        {notices.map((notice) => (
          <li key={notice.kind}>{describeNotice(notice)}</li>
        ))}
      </ul>
    </Notice>
  );
}
