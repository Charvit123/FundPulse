import clsx from 'clsx';
import { Link, useParams, useSearchParams } from 'react-router';
import { Badge } from '@/components/Badge';
import { ButtonLink } from '@/components/Button';
import { Card } from '@/components/Card';
import { PageContainer } from '@/components/Page';
import { ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { describePlan, fundPath } from '@/features/funds/describe-fund';
import type { FundPlan } from '@/features/funds/fund-data';
import { useFund } from '@/features/funds/use-funds';
import { HISTORY_SIZES } from '@/features/official-nav/nav-data';
import { NavHistoryCard } from '@/features/official-nav/NavHistoryCard';
import { OfficialNavCard } from '@/features/official-nav/OfficialNavCard';

/** One plan of a fund. The scheme code in the address says which. */
export function FundPage() {
  const { schemeCode = '' } = useParams();
  const [params, setParams] = useSearchParams();
  const { data, error, refetch } = useFund(schemeCode);

  if (!data) {
    return (
      <PageContainer title="Fund" purpose={`Scheme code ${schemeCode}`}>
        <Card>
          {error ? (
            <div className="grid justify-items-start gap-3">
              <ErrorState error={error} onRetry={() => void refetch()} />
              <ButtonLink to="/funds" variant="quiet">
                Explore mutual funds
              </ButtonLink>
            </div>
          ) : (
            <LoadingState label="fund" />
          )}
        </Card>
      </PageContainer>
    );
  }

  const { fund, demo, sources } = data;
  const page = /^[1-9]\d{0,4}$/.test(params.get('page') ?? '') ? Number(params.get('page')) : 1;
  const size = HISTORY_SIZES.find((option) => String(option) === params.get('size')) ?? 25;

  return (
    <PageContainer
      title={fund.name}
      purpose={[fund.amcName, fund.categoryName].filter(Boolean).join(' · ')}
      actions={demo && <Badge tone="gold">Demo data, not a real fund</Badge>}
    >
      <Card>
        <PlanSwitch plans={fund.plans} selected={schemeCode} />
        <p className="mt-3 text-note text-muted">{sources.join('. ')}</p>
      </Card>
      <OfficialNavCard schemeCode={schemeCode} />
      <NavHistoryCard
        schemeCode={schemeCode}
        page={page}
        size={size}
        onChange={(change) => {
          const next = new URLSearchParams();
          const nextSize = change.size ?? size;
          if (change.page > 1) next.set('page', String(change.page));
          if (nextSize !== HISTORY_SIZES[0]) next.set('size', String(nextSize));
          setParams(next, { preventScrollReset: true });
        }}
      />
    </PageContainer>
  );
}

/** Each plan and option has its own scheme code and NAV, so switching changes the address. */
function PlanSwitch({ plans, selected }: { plans: readonly FundPlan[]; selected: string }) {
  return (
    <nav aria-label="Plans and options of this fund">
      <p className="mb-2 text-note font-semibold text-muted">Plan, option and scheme code</p>
      <ul className="flex flex-wrap gap-2">
        {plans.map((plan) => {
          const isSelected = plan.schemeCode === selected;
          return (
            <li key={plan.schemeCode}>
              <Link
                to={fundPath(plan.schemeCode)}
                aria-current={isSelected ? 'page' : undefined}
                className={clsx(
                  'inline-flex min-h-11 flex-wrap items-center gap-x-2 rounded-tile px-4 py-1.5 transition-colors',
                  isSelected ? 'bg-action text-on-action' : 'bg-chip hover:text-muted',
                )}
              >
                <span className="font-semibold">{describePlan(plan)}</span>
                <span className="text-note">{plan.schemeCode}</span>
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
