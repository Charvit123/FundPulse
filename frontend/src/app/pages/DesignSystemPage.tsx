import { Info, Plus } from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { Badge, StatusBadge, type DataStatus } from '@/components/Badge';
import { Button, IconButton } from '@/components/Button';
import { Card, CardHeader, EstimateCard } from '@/components/Card';
import { DataTable, type Column, type TableSort } from '@/components/DataTable';
import { ErrorBoundary } from '@/components/ErrorBoundary';
import { SelectField, TextField } from '@/components/Field';
import { Notice } from '@/components/Notice';
import { PageContainer } from '@/components/Page';
import { EmptyState, ErrorState, UnavailableState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { Tooltip } from '@/components/Tooltip';
import { ApiError } from '@/lib/api-client';
import { sortRows } from '@/lib/sort-rows';

const swatches = [
  ['Page', 'bg-page'],
  ['Card', 'bg-card'],
  ['Chip', 'bg-chip'],
  ['Track', 'bg-track'],
  ['Line', 'bg-line'],
  ['Control', 'bg-control'],
  ['Muted', 'bg-muted'],
  ['Ink', 'bg-ink'],
  ['Action', 'bg-action'],
  ['Gain', 'bg-gain'],
  ['Loss', 'bg-loss'],
  ['Warning', 'bg-warning-surface'],
  ['Gold', 'bg-gold'],
  ['Series 1', 'bg-series-1'],
  ['Series 2', 'bg-series-2'],
  ['Series 3', 'bg-series-3'],
] as const;

const statuses: DataStatus[] = [
  'CURRENT',
  'DELAYED',
  'PARTIAL',
  'STALE',
  'WITHHELD',
  'UNAVAILABLE',
];

interface DemoRow {
  name: string;
  category: string;
  holdings: number | null;
  disclosed: string;
}

const demoRows: DemoRow[] = [
  { name: 'Demo Fund A', category: 'Demo category 1', holdings: 48, disclosed: '30 Nov 2026' },
  { name: 'Demo Fund B', category: 'Demo category 2', holdings: null, disclosed: '31 Oct 2026' },
  { name: 'Demo Fund C', category: 'Demo category 1', holdings: 62, disclosed: '30 Nov 2026' },
];

const demoColumns: Column<DemoRow>[] = [
  { id: 'name', header: 'Fund', cell: (row) => row.name, sortable: true },
  { id: 'category', header: 'Category', cell: (row) => row.category },
  { id: 'disclosed', header: 'Portfolio as of', cell: (row) => row.disclosed },
  {
    id: 'holdings',
    header: 'Holdings',
    cell: (row) => row.holdings,
    numeric: true,
    sortable: true,
  },
];

/** Every shared component in one place, for review in both themes. All content is invented. */
export function DesignSystemPage() {
  return (
    <PageContainer
      title="Design system"
      purpose="The shared parts that every page is built from. Use the theme switch to compare both themes."
    >
      <Notice title="Demo content only" tone="warning">
        Every fund and value on this page is invented. This page is for developers and is left out
        of a normal production build.
      </Notice>

      <Section title="Colours" description="Role names, with a matching value in each theme">
        <ul className="grid grid-cols-2 gap-3 tablet:grid-cols-4 desktop:grid-cols-8">
          {swatches.map(([name, background]) => (
            <li key={name} className="text-note text-muted">
              <span className={`mb-1 block h-12 rounded-item border border-line ${background}`} />
              {name}
            </li>
          ))}
        </ul>
      </Section>

      <Section title="Typography" description="Source Serif 4 and Figtree, served by FundPulse">
        <div className="grid gap-3">
          <p className="font-serif text-figure font-semibold tracking-tight">Main figure ₹0.00</p>
          <p className="font-serif text-headline font-semibold tracking-tight">Page headline</p>
          <p className="font-serif text-title font-semibold tracking-tight">Card title</p>
          <p className="text-metric font-bold tracking-tight">Metric value 00.00%</p>
          <p>Body and table text</p>
          <p className="text-note text-muted">Notes, badges and table headers</p>
        </div>
      </Section>

      <div className="grid gap-4.5 desktop:grid-cols-2">
        <Section title="Buttons">
          <div className="flex flex-wrap items-center gap-3">
            <Button icon={Plus}>Primary</Button>
            <Button variant="secondary">Secondary</Button>
            <Button variant="quiet">Quiet</Button>
            <Button disabled>Disabled</Button>
            <Tooltip content="A tooltip explains a term. It never holds a date or a warning.">
              <IconButton icon={Info} label="About tooltips" />
            </Tooltip>
          </div>
        </Section>
        <Section title="Badges">
          <div className="flex flex-wrap gap-2.5">
            {statuses.map((status) => (
              <StatusBadge key={status} status={status} />
            ))}
            <Badge tone="gold">Estimate</Badge>
            <Badge tone="outline">Official NAV</Badge>
          </div>
        </Section>
      </div>

      <Section title="Inputs">
        <div className="grid items-start gap-4.5 tablet:grid-cols-3">
          <TextField
            type="search"
            label="Search"
            placeholder="Fund, AMC or scheme code"
            hint="Starts after 2 characters."
          />
          <SelectField
            label="Plan"
            options={[
              { value: 'direct', label: 'Direct' },
              { value: 'regular', label: 'Regular' },
            ]}
          />
          <TextField
            label="Scheme code"
            defaultValue="12AB"
            error="Use digits only, such as 123456."
          />
        </div>
      </Section>

      <DemoTable />

      <div className="grid gap-4.5 desktop:grid-cols-3">
        <EstimateCard>
          <Badge tone="gold">Estimate</Badge>
          <p className="mt-3 font-serif text-title font-semibold">Estimate card</p>
          <p>Only estimates may use the green card.</p>
        </EstimateCard>
        <EstimateCard tone="stale">
          <StatusBadge status="STALE" />
          <p className="mt-3 font-serif text-title font-semibold">Stale estimate card</p>
          <p>Turns grey when new prices stop arriving.</p>
        </EstimateCard>
        <EstimateCard tone="withheld">
          <StatusBadge status="WITHHELD" />
          <p className="mt-3 font-serif text-title font-semibold">Withheld estimate card</p>
          <p>Shows the reason and no number.</p>
        </EstimateCard>
      </div>

      <div className="grid gap-4.5 tablet:grid-cols-2">
        <Section title="Loading">
          <LoadingState label="demo panel" />
        </Section>
        <Section title="Empty">
          <EmptyState
            title="No funds match these filters"
            description="Category: Demo category 3."
            action={<Button variant="secondary">Clear filters</Button>}
          />
        </Section>
        <Section title="Error">
          <ErrorState
            error={new ApiError('http', 'Demo error', { status: 500 })}
            onRetry={() => undefined}
          />
        </Section>
        <Section title="Unavailable">
          <UnavailableState
            title="Not licensed yet"
            description="Benchmark data cannot be shown until its licence is approved."
          />
        </Section>
        <Section title="Error boundary" description="A fault stays inside its own panel">
          <ErrorBoundary>
            <BreakablePanel />
          </ErrorBoundary>
        </Section>
      </div>
    </PageContainer>
  );
}

function Section({
  title,
  description,
  children,
}: {
  title: string;
  description?: string;
  children: ReactNode;
}) {
  return (
    <Card>
      <CardHeader title={title} description={description} />
      {children}
    </Card>
  );
}

function DemoTable() {
  const [sort, setSort] = useState<TableSort>({ columnId: 'name', direction: 'ascending' });
  const rows = sortRows(
    demoRows,
    (row) => (sort.columnId === 'holdings' ? row.holdings : row.name),
    sort.direction,
  );
  return (
    <DataTable
      caption="Demo funds"
      columns={demoColumns}
      rows={rows}
      rowKey={(row) => row.name}
      sort={sort}
      onSortChange={setSort}
    />
  );
}

function BreakablePanel() {
  const [broken, setBroken] = useState(false);
  if (broken) throw new Error('Demo fault from the design system page');
  return (
    <Button variant="secondary" onClick={() => setBroken(true)}>
      Break this panel
    </Button>
  );
}
