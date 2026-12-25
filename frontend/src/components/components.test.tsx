import { act, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { ApiError } from '@/lib/api-client';
import { StatusBadge } from './Badge';
import { Button } from './Button';
import { EstimateCard, type EstimateTone } from './Card';
import { DataTable, type Column, type TableSort } from './DataTable';
import { ErrorBoundary } from './ErrorBoundary';
import { SelectField, TextField } from './Field';
import { ErrorState } from './PanelState';
import { LoadingState } from './Skeleton';
import { Tooltip } from './Tooltip';

describe('Button', () => {
  it('does not submit a form unless asked to', () => {
    render(<Button>Clear</Button>);
    expect(screen.getByRole('button', { name: 'Clear' })).toHaveAttribute('type', 'button');
  });

  it('ignores clicks while disabled', async () => {
    const onClick = vi.fn();
    render(
      <Button disabled onClick={onClick}>
        Compare
      </Button>,
    );
    await userEvent.click(screen.getByRole('button'));
    expect(onClick).not.toHaveBeenCalled();
  });
});

describe('Field', () => {
  it('connects the label, hint and error to the input', () => {
    render(<TextField label="Scheme code" hint="Six digits" error="Use digits only" />);
    const input = screen.getByRole('textbox', { name: 'Scheme code' });
    expect(input).toBeInvalid();
    expect(input).toHaveAccessibleDescription('Six digits Use digits only');
  });

  it('offers the options of a select', async () => {
    render(
      <SelectField
        label="Plan"
        options={[
          { value: 'direct', label: 'Direct' },
          { value: 'regular', label: 'Regular' },
        ]}
      />,
    );
    await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Plan' }), 'Regular');
    expect(screen.getByRole('combobox')).toHaveValue('regular');
  });
});

describe('EstimateCard', () => {
  it.each<EstimateTone>(['current', 'stale', 'withheld'])(
    'always shows the exact disclaimer when %s',
    (tone) => {
      render(<EstimateCard tone={tone}>Demo</EstimateCard>);
      expect(
        screen.getByText(
          'Indicative NAV is an estimate, not the official NAV published by the AMC. It is not a transaction price or a guarantee of the NAV applicable to any purchase or redemption.',
        ),
      ).toBeVisible();
    },
  );
});

describe('StatusBadge', () => {
  it('uses a word, not only a colour', () => {
    render(<StatusBadge status="WITHHELD" />);
    expect(screen.getByText('Withheld')).toBeVisible();
  });
});

describe('panel states', () => {
  it('announces what is loading', () => {
    render(<LoadingState label="fund list" />);
    expect(screen.getByRole('status')).toHaveTextContent('Loading fund list');
  });

  it('explains an error and offers to try again', async () => {
    const onRetry = vi.fn();
    render(<ErrorState error={new ApiError('network', 'x')} onRetry={onRetry} />);
    expect(screen.getByRole('alert')).toHaveTextContent('FundPulse could not be reached');
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(onRetry).toHaveBeenCalledOnce();
  });
});

describe('ErrorBoundary', () => {
  it('keeps a fault inside its panel and recovers', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {});
    let broken = true;
    const Panel = () => {
      if (broken) throw new Error('Test fault');
      return <p>Working</p>;
    };
    render(
      <>
        <p>Other panel</p>
        <ErrorBoundary>
          <Panel />
        </ErrorBoundary>
      </>,
    );
    expect(screen.getByRole('alert')).toHaveTextContent('This section could not be loaded');
    expect(screen.getByText('Other panel')).toBeVisible();
    broken = false;
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(screen.getByText('Working')).toBeVisible();
  });
});

// jsdom hides popovers and cannot open them, so the tip is looked up as a hidden element.
describe('Tooltip', () => {
  it('opens on focus, describes its button and closes with Escape', async () => {
    render(
      <Tooltip content="Share of equity with a price">
        <button type="button">Coverage</button>
      </Tooltip>,
    );
    await userEvent.tab();
    expect(screen.getByRole('button')).toHaveAccessibleDescription('Share of equity with a price');
    await userEvent.keyboard('{Escape}');
    expect(screen.queryByRole('tooltip', { hidden: true })).not.toBeInTheDocument();
  });

  it('stays open briefly after the pointer leaves, so that it can be reached', () => {
    vi.useFakeTimers();
    try {
      render(
        <Tooltip content="Help">
          <button type="button">Coverage</button>
        </Tooltip>,
      );
      const button = screen.getByRole('button');
      act(() => button.focus());
      act(() => button.blur());
      expect(screen.getByRole('tooltip', { hidden: true })).toBeInTheDocument();
      act(() => {
        vi.advanceTimersByTime(200);
      });
      expect(screen.queryByRole('tooltip', { hidden: true })).not.toBeInTheDocument();
    } finally {
      vi.useRealTimers();
    }
  });
});

describe('DataTable', () => {
  interface Row {
    name: string;
    count: number | null;
  }
  const rows: Row[] = [
    { name: 'Demo B', count: 0 },
    { name: 'Demo A', count: null },
  ];
  const columns: Column<Row>[] = [
    { id: 'name', header: 'Fund', cell: (row) => row.name, sortable: true },
    { id: 'count', header: 'Holdings', cell: (row) => row.count, numeric: true, sortable: true },
  ];

  function SortableTable({ onSort }: { onSort: (sort: TableSort) => void }) {
    const [sort, setSort] = useState<TableSort>();
    return (
      <DataTable
        caption="Demo funds"
        columns={columns}
        rows={rows}
        rowKey={(row) => row.name}
        sort={sort}
        onSortChange={(next) => {
          setSort(next);
          onSort(next);
        }}
      />
    );
  }

  it('shows zero as zero and a missing value in words', () => {
    render(
      <DataTable caption="Demo funds" columns={columns} rows={rows} rowKey={(row) => row.name} />,
    );
    const table = screen.getByRole('table', { name: 'Demo funds' });
    const [, first, second] = within(table).getAllByRole('row');
    expect(within(first!).getByRole('cell')).toHaveTextContent('0');
    expect(within(second!).getByRole('cell')).toHaveTextContent('Not available');
    expect(within(second!).getByRole('rowheader')).toHaveTextContent('Demo A');
  });

  it('sorts numbers high to low first, then reverses', async () => {
    const onSort = vi.fn();
    render(<SortableTable onSort={onSort} />);
    const header = screen.getByRole('columnheader', { name: 'Holdings' });
    expect(header).not.toHaveAttribute('aria-sort');
    await userEvent.click(within(header).getByRole('button'));
    expect(header).toHaveAttribute('aria-sort', 'descending');
    await userEvent.click(within(header).getByRole('button'));
    expect(onSort).toHaveBeenLastCalledWith({ columnId: 'count', direction: 'ascending' });
  });

  it('offers the same sorting on phones, where the header is hidden', async () => {
    const onSort = vi.fn();
    render(<SortableTable onSort={onSort} />);
    await userEvent.selectOptions(
      screen.getByRole('combobox', { name: 'Sort by' }),
      'Fund, Z to A',
    );
    expect(onSort).toHaveBeenCalledWith({ columnId: 'name', direction: 'descending' });
  });
});
