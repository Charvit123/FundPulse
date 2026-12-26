import type { LucideIcon } from 'lucide-react';
import type { ReactNode } from 'react';
import { Badge } from '@/components/Badge';
import { Card } from '@/components/Card';
import { Notice } from '@/components/Notice';
import { PageContainer } from '@/components/Page';
import { EmptyState, ErrorState, UnavailableState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import type { FundPlan } from '@/features/funds/fund-data';
import { useAmcs, useFund } from '@/features/funds/use-funds';
import { ApiError } from '@/lib/api-client';
import type { DataOrigin } from '@/lib/parse';
import { codesOf, MAX_FUNDS, type Slots } from './comparison-search';
import { nameOf } from './describe-comparison';
import { FundPicker } from './FundPicker';

interface FundSetAnswer extends DataOrigin {
  funds: readonly (FundPlan & { name: string })[];
  unknownCodes: readonly string[];
}

interface FundSetPageProps<Answer extends FundSetAnswer> {
  title: string;
  purpose: string;
  icon: LucideIcon;
  slots: Slots;
  /** Codes in the address after the fifth. */
  tooMany: number;
  onSlotsChange: (slots: Slots) => void;
  answer: {
    data: Answer | undefined;
    error: Error | null;
    isPlaceholderData: boolean;
    refetch: () => unknown;
  };
  /** Shown for at least two known funds. The second argument is true while other funds load. */
  children: (data: Answer, isUpdating: boolean) => ReactNode;
  /** Below everything, also when there is only one known fund. */
  footer: ReactNode;
}

/** A page about two to five plans, which are in the address. It has the search and every state without a result. */
export function FundSetPage<Answer extends FundSetAnswer>({
  title,
  purpose,
  icon,
  slots,
  tooMany,
  onSlotsChange,
  answer: { data, error, isPlaceholderData, refetch },
  children,
  footer,
}: FundSetPageProps<Answer>) {
  const codes = codesOf(slots);
  const single = useFund(codes[0] ?? '', { enabled: codes.length === 1 });
  const names = new Map(data?.funds.map((fund) => [fund.schemeCode, nameOf(fund, data.funds)]));
  if (single.data && codes[0]) names.set(codes[0], single.data.fund.name);

  return (
    <PageContainer
      title={title}
      purpose={purpose}
      actions={
        data?.demo && codes.length > 1 && <Badge tone="gold">Demo data, not real funds</Badge>
      }
    >
      <FundPicker slots={slots} names={names} onChange={onSlotsChange} />
      {tooMany > 0 && (
        <Notice tone="warning" title={`Only the first ${MAX_FUNDS} funds of this link are shown`}>
          You can compare up to {MAX_FUNDS} funds at a time.
        </Notice>
      )}
      {codes.length < 2 ? (
        <TooFew count={codes.length} icon={icon} />
      ) : !data || (error && isPlaceholderData) ? (
        <Card>
          {error instanceof ApiError && error.status === 404 ? (
            <EmptyState
              icon={icon}
              title="None of these funds is available"
              description="Check the scheme codes in the link, or remove the funds above and search for others."
            />
          ) : error ? (
            <ErrorState error={error} onRetry={() => void refetch()} />
          ) : (
            <LoadingState label="comparison" rows={8} />
          )}
        </Card>
      ) : (
        <div className="grid grid-cols-1 gap-4.5" aria-busy={isPlaceholderData}>
          {isPlaceholderData && (
            <p role="status" className="text-note text-muted">
              Updating the comparison
            </p>
          )}
          {error && (
            <Notice tone="warning" live title="The comparison could not be refreshed">
              It may be out of date.
            </Notice>
          )}
          {!isPlaceholderData && (
            <UnknownCodes
              codes={data.unknownCodes.filter((code) => slots.includes(code))}
              hasOthers={data.funds.length > 1}
            />
          )}
          {data.funds.filter(({ schemeCode }) => slots.includes(schemeCode)).length > 1 &&
            children(data, isPlaceholderData)}
          <p className="max-w-[92ch] text-note text-muted">
            {footer} {data.sources.join('. ')}
          </p>
        </div>
      )}
    </PageContainer>
  );
}

function UnknownCodes({ codes, hasOthers }: { codes: readonly string[]; hasOthers: boolean }) {
  if (codes.length === 0) return null;
  return (
    <Notice
      tone="warning"
      title={
        codes.length === 1
          ? `No fund with the scheme code ${codes[0]} is available`
          : `No funds with the scheme codes ${codes.join(', ')} are available`
      }
    >
      {hasOthers ? 'The others are compared below.' : 'Remove it and add another fund.'}
    </Notice>
  );
}

function TooFew({ count, icon }: { count: number; icon: LucideIcon }) {
  const amcs = useAmcs();
  return (
    <Card>
      {amcs.data?.length === 0 ? (
        <UnavailableState
          title="No fund data is available yet"
          description="Funds can be compared once FundPulse has permission to show an official list of schemes."
        />
      ) : (
        <EmptyState
          icon={icon}
          title={count === 0 ? 'Add two funds to compare them' : 'Add one more fund to compare'}
          description="Search above and choose a plan. Growth options of the same plan type compare best."
        />
      )}
    </Card>
  );
}
