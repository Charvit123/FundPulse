import { ArrowLeft } from 'lucide-react';
import { useMemo, type ReactNode } from 'react';
import { Link } from 'react-router';
import { Badge } from '@/components/Badge';
import { ButtonLink } from '@/components/Button';
import { Card } from '@/components/Card';
import { ChoiceBar } from '@/components/ChoiceBar';
import { SelectField } from '@/components/Field';
import { Notice } from '@/components/Notice';
import { PageContainer } from '@/components/Page';
import { ErrorState, UnavailableState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { estimatePath } from '@/features/funds/describe-fund';
import { useFund } from '@/features/funds/use-funds';
import type { ChangeParam } from '@/features/funds/use-plan-search';
import { formatDay } from '@/lib/format';
import type {
  AccuracyFigures,
  AccuracyOverview,
  AccuracyScope,
  DayError,
  PlanAccuracy,
} from './accuracy-data';
import { AccuracyNotes } from './AccuracyNotes';
import { AccuracyTiles } from './AccuracyTiles';
import { DailyErrorCard } from './DailyErrorCard';
import { DayTable } from './DayTable';
import {
  accuracyPeriodChoices,
  basisChoices,
  basisTexts,
  headlineOf,
  noAccuracyTexts,
  plural,
  withoutSign,
} from './describe-accuracy';
import { ExclusionsCard } from './ExclusionsCard';
import { FundAccuracyTable } from './FundAccuracyTable';
import { GroupTable } from './GroupTable';
import { MatchCard } from './MatchCard';
import { useAccuracyOverview, usePlanAccuracy } from './use-accuracy';
import { useAccuracySearch, type AccuracySearch } from './use-accuracy-search';

interface MenuPageProps {
  title: string;
  purpose: string;
}

type Search = ReturnType<typeof useAccuracySearch>;

/** Past estimates beside the official NAVs, for all funds or for the one in the address. */
export function AccuracyPage(props: MenuPageProps) {
  const page = useAccuracySearch();
  return page.search.scheme ? (
    <OneFund {...props} {...page} key={page.search.scheme} />
  ) : (
    <AllFunds {...props} {...page} />
  );
}

function AllFunds({ search, change, linkTo, ...page }: MenuPageProps & Search) {
  const query = useAccuracyOverview(search);
  const { data } = query;
  return (
    <Frame {...page} {...query} search={search} change={change} categories={data?.categories ?? []}>
      {data && (
        <>
          <AccuracyTiles summary={data.summary} ofOneFund={false} />
          <DailyErrorCard days={data.days} ofOneFund={false} />
          <GroupTable groups={data.groups} />
          <FundAccuracyTable search={search} onChange={change} linkTo={linkTo} />
          <ExclusionsCard exclusions={data.exclusions} ofOneFund={false} />
        </>
      )}
    </Frame>
  );
}

function OneFund({ search, change, linkTo, ...page }: MenuPageProps & Search) {
  const query = usePlanAccuracy(search.scheme, search);
  const { data } = query;
  const fund = useFund(search.scheme);
  const days = useMemo(() => toDayErrors(data), [data]);
  return (
    <Frame
      {...page}
      {...query}
      search={search}
      change={change}
      fund={
        <FundLine
          name={fund.data?.fund.name ?? 'Fund'}
          schemeCode={search.scheme}
          allFunds={linkTo()}
        />
      }
    >
      {data && (
        <>
          <AccuracyTiles summary={data.summary} ofOneFund />
          <div className="grid grid-cols-1 items-start gap-4.5 desktop:grid-cols-[3fr_2fr]">
            <DailyErrorCard days={days} ofOneFund />
            <MatchCard results={data.results} />
          </div>
          <DayTable results={data.results} />
          <GroupTable groups={data.groups} />
          <ExclusionsCard exclusions={data.exclusions} ofOneFund />
        </>
      )}
    </Frame>
  );
}

const toDayErrors = (data: PlanAccuracy | undefined): DayError[] =>
  (data?.results ?? [])
    .flatMap(({ date, comparison }) =>
      comparison
        ? [
            {
              date,
              error: withoutSign(comparison.errorPercent),
              noChangeError: withoutSign(comparison.noChangeErrorPercent),
            },
          ]
        : [],
    )
    .toReversed();

interface FrameProps extends MenuPageProps {
  data: AccuracyFigures | undefined;
  error: unknown;
  isPlaceholderData: boolean;
  refetch: () => unknown;
  search: AccuracySearch;
  change: ChangeParam;
  /** Given when the reader can choose between categories. */
  categories?: AccuracyOverview['categories'];
  /** Names the fund when the page is about one. */
  fund?: ReactNode;
  /** The figures. Shown only when there are any. */
  children: ReactNode;
}

/** Heading, filters, states and notes, which are the same for all funds and for one. */
function Frame({
  title,
  purpose,
  data,
  error,
  isPlaceholderData,
  refetch,
  search,
  change,
  categories,
  fund,
  children,
}: FrameProps) {
  const reason = data?.unavailable && noAccuracyTexts[data.unavailable];
  return (
    <PageContainer
      title={title}
      heading={data && !reason ? headlineOf(data.summary, fund !== undefined) : undefined}
      purpose={data && !reason ? describeScope(data) : purpose}
    >
      {fund}
      <Filters search={search} change={change} categories={categories} scope={data?.scope} />
      {!data ? (
        <Card>
          {error ? (
            <ErrorState error={error} onRetry={() => void refetch()} />
          ) : (
            <LoadingState label="accuracy figures" rows={8} />
          )}
        </Card>
      ) : (
        <div className="grid grid-cols-1 gap-4.5" aria-busy={isPlaceholderData}>
          {error !== null && (
            <Notice tone="warning" live title="The figures could not be refreshed">
              They may be out of date.
            </Notice>
          )}
          {reason ? (
            <Card>
              <UnavailableState title={reason.title} description={reason.text} />
            </Card>
          ) : (
            <>
              <Origin data={data} />
              {children}
            </>
          )}
        </div>
      )}
      <AccuracyNotes scope={data?.scope} />
    </PageContainer>
  );
}

function describeScope({ summary, scope }: AccuracyFigures): string {
  const { comparisons, days, funds } = summary;
  const counted =
    funds > 1
      ? `${plural(comparisons, 'comparison')} of ${plural(funds, 'fund')} on ${plural(days, 'trading day')}`
      : `${plural(days, 'trading day')} compared`;
  return `${counted} with the official NAV published later, in the period from ${formatDay(scope.from)} to ${formatDay(scope.to)}. This describes the past and promises nothing.`;
}

function Origin({ data }: { data: AccuracyFigures }) {
  return data.demo ? (
    <Notice title="These results are invented and say nothing about real accuracy">
      Funds, prices and NAVs are demo data. FundPulse makes no claim about the accuracy of its
      estimates for real funds. {data.sources.join('. ')}
    </Notice>
  ) : (
    <p className="text-note text-muted">{data.sources.join('. ')}</p>
  );
}

interface FiltersProps {
  search: AccuracySearch;
  change: ChangeParam;
  categories?: AccuracyOverview['categories'];
  scope?: AccuracyScope;
}

function Filters({ search, change, categories, scope }: FiltersProps) {
  const versions = scope?.estimateVersions ?? [];
  const known = categories?.some(({ code }) => code === search.category) ?? false;
  return (
    <Card>
      <div className="flex flex-wrap items-end gap-x-6 gap-y-3.5">
        <ChoiceBar
          label="Period"
          choices={accuracyPeriodChoices}
          value={search.period}
          onChange={(period) => change('period', period)}
        />
        <ChoiceBar
          label="Estimate to compare"
          choices={basisChoices}
          value={search.basis}
          onChange={(basis) => change('basis', basis)}
        />
        {categories && (
          <SelectField
            className="w-full tablet:w-60"
            label="Category"
            value={search.category}
            onChange={(event) => change('category', event.target.value)}
            options={[
              { value: '', label: 'All with estimates' },
              ...(search.category && !known
                ? [{ value: search.category, label: search.category }]
                : []),
              ...categories.map(({ code, name }) => ({ value: code, label: name })),
            ]}
          />
        )}
        {scope && versions.length > 1 && (
          <SelectField
            className="w-full tablet:w-44"
            label="Method version"
            value={scope.estimateVersion}
            onChange={(event) => change('method', event.target.value)}
            options={versions.map((version) => ({ value: version, label: version }))}
          />
        )}
      </div>
      <p className="mt-3 max-w-[92ch] text-note text-muted">{basisTexts[search.basis]}</p>
    </Card>
  );
}

interface FundLineProps {
  name: string;
  schemeCode: string;
  allFunds: string;
}

function FundLine({ name, schemeCode, allFunds }: FundLineProps) {
  return (
    <div className="flex flex-wrap items-center justify-between gap-3">
      <p className="flex min-w-0 flex-wrap items-center gap-x-3 gap-y-1.5">
        <Link to={estimatePath(schemeCode)} className="text-movement font-semibold hover:underline">
          {name}
        </Link>
        <Badge>{schemeCode}</Badge>
      </p>
      <ButtonLink to={allFunds} variant="secondary" icon={ArrowLeft}>
        All funds
      </ButtonLink>
    </div>
  );
}
