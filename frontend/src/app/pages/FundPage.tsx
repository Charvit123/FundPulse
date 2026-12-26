import clsx from 'clsx';
import { ArrowLeftRight } from 'lucide-react';
import { useEffect, useRef } from 'react';
import { Link, NavLink, Outlet, useLocation, useMatch, useParams } from 'react-router';
import { Badge } from '@/components/Badge';
import { ButtonLink } from '@/components/Button';
import { Card } from '@/components/Card';
import { PageContainer } from '@/components/Page';
import { ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { comparePath } from '@/features/comparison/comparison-search';
import {
  describePlan,
  estimatePath,
  fundPath,
  holdingsPath,
  performancePath,
  riskPath,
  sectorsPath,
} from '@/features/funds/describe-fund';
import type { FundPlan } from '@/features/funds/fund-data';
import { useFund } from '@/features/funds/use-funds';
import type { FundContext } from './fund-context';

/** One plan of a fund, with its sections. The scheme code in the address says which plan. */
export function FundPage() {
  const { schemeCode = '' } = useParams();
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
  return (
    <PageContainer
      title={fund.name}
      purpose={[fund.amcName, fund.categoryName].filter(Boolean).join(' · ')}
      actions={
        <div className="flex flex-wrap items-center gap-3">
          {demo && <Badge tone="gold">Demo data, not a real fund</Badge>}
          <ButtonLink to={comparePath([schemeCode])} variant="secondary" icon={ArrowLeftRight}>
            Compare
          </ButtonLink>
        </div>
      }
    >
      <Card>
        <PlanSwitch plans={fund.plans} selected={schemeCode} />
        <p className="mt-3 text-note text-muted">{sources.join('. ')}</p>
      </Card>
      <FundTabs schemeCode={schemeCode} />
      <Outlet context={{ fund, schemeCode } satisfies FundContext} />
    </PageContainer>
  );
}

function FundTabs({ schemeCode }: { schemeCode: string }) {
  const tabs = [
    { to: fundPath(schemeCode), label: 'Overview' },
    { to: estimatePath(schemeCode), label: 'Indicative NAV' },
    { to: performancePath(schemeCode), label: 'Performance' },
    { to: holdingsPath(schemeCode), label: 'Holdings' },
    { to: sectorsPath(schemeCode), label: 'Sectors' },
    { to: riskPath(schemeCode), label: 'Risk' },
  ];
  const list = useRef<HTMLUListElement>(null);
  const { pathname } = useLocation();
  // On a phone the row is wider than the screen, and the open section must not be out of sight.
  useEffect(() => {
    const row = list.current;
    const open = row?.querySelector<HTMLElement>('[aria-current=page]');
    if (row && open) {
      const hidden = open.getBoundingClientRect().right - row.getBoundingClientRect().right;
      if (hidden > 0) row.scrollLeft += hidden;
    }
  }, [pathname]);
  return (
    <nav aria-label="Sections of this fund" className="border-b border-line">
      <ul ref={list} className="flex gap-1 overflow-x-auto">
        {tabs.map(({ to, label }) => (
          <li key={to}>
            <NavLink
              to={to}
              end
              preventScrollReset
              className={({ isActive }) =>
                clsx(
                  'inline-flex min-h-11 items-center border-b-3 px-4 font-semibold whitespace-nowrap',
                  isActive ? 'border-action' : 'border-transparent text-muted hover:text-ink',
                )
              }
            >
              {label}
            </NavLink>
          </li>
        ))}
      </ul>
    </nav>
  );
}

const sectionPaths: Partial<Record<string, (schemeCode: string) => string>> = {
  estimate: estimatePath,
  performance: performancePath,
  holdings: holdingsPath,
  sectors: sectorsPath,
  risk: riskPath,
};

/** Each plan and option has its own scheme code and NAV, so switching changes the address. The section stays. */
function PlanSwitch({ plans, selected }: { plans: readonly FundPlan[]; selected: string }) {
  const section = useMatch('/funds/:schemeCode/:section')?.params.section ?? '';
  const path = sectionPaths[section] ?? fundPath;
  return (
    <nav aria-label="Plans and options of this fund">
      <p className="mb-2 text-note font-semibold text-muted">Plan, option and scheme code</p>
      <ul className="flex flex-wrap gap-2">
        {plans.map((plan) => {
          const isSelected = plan.schemeCode === selected;
          return (
            <li key={plan.schemeCode}>
              <Link
                to={path(plan.schemeCode)}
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
