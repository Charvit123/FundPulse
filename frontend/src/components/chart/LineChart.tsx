import { useEffect, useEffectEvent, useRef, useState, type KeyboardEvent } from 'react';
import { formatDay, formatIstTime } from '@/lib/format';
import { useTheme } from '@/lib/theme';
import type { ChartHandle, ChartPoint } from './draw-chart';

interface LineChartProps {
  /** Names the chart for screen readers. */
  label: string;
  /** At least one, oldest first. */
  points: readonly ChartPoint[];
  /** Formats the exact text of a point, never a value read back from the drawing. */
  formatValue: (value: string) => string;
  formatNumber: (value: number) => string;
  /** The unit, shown above the axis. */
  unit: string;
  zeroLine?: boolean;
}

const formatAt = (at: string) => (at.length === 10 ? formatDay(at) : formatIstTime(new Date(at)));

/**
 * One series over time. Hover, touch or arrow keys choose a point, whose date or time and exact value are shown above the
 * drawing. The caller must offer the same values as a table.
 */
export function LineChart({
  label,
  points,
  formatValue,
  formatNumber,
  unit,
  zeroLine = false,
}: LineChartProps) {
  const canvas = useRef<HTMLDivElement>(null);
  const chart = useRef<ChartHandle>(null);
  const [chosen, setChosen] = useState<number | null>(null);
  const [failed, setFailed] = useState(false);
  const theme = useTheme();
  const formatAxis = useEffectEvent((value: number) => formatNumber(value));

  useEffect(() => {
    let active = true;
    // Loaded only when a chart is shown, because the library is larger than the rest of a page.
    import('./draw-chart')
      .then(({ drawChart }) => {
        if (!active || !canvas.current) return;
        chart.current = drawChart(canvas.current, {
          points,
          formatNumber: (value) => formatAxis(value),
          zeroLine,
          onHover: setChosen,
        });
        setFailed(false);
      })
      .catch(() => {
        if (active) setFailed(true);
      });
    return () => {
      active = false;
      chart.current?.remove();
      chart.current = null;
      setChosen(null);
    };
  }, [points, zeroLine, theme]);

  const last = points.length - 1;
  const index = Math.min(chosen ?? last, last);
  const point = points[index]!;

  const choose = (next: number | null) => {
    setChosen(next);
    chart.current?.show(next);
  };

  const onKeyDown = (event: KeyboardEvent) => {
    const step = Math.max(1, Math.round(points.length / 20));
    const targets: Record<string, number> = {
      ArrowLeft: index - 1,
      ArrowDown: index - 1,
      ArrowRight: index + 1,
      ArrowUp: index + 1,
      PageDown: index - step,
      PageUp: index + step,
      Home: 0,
      End: last,
    };
    const target = targets[event.key];
    if (target === undefined) return;
    event.preventDefault();
    choose(Math.min(last, Math.max(0, target)));
  };

  return (
    <div className="grid gap-2">
      <div className="flex flex-wrap items-baseline justify-between gap-x-4">
        <p>
          <span className="text-metric font-semibold tracking-tight">
            {formatValue(point.value)}
          </span>{' '}
          <span className="text-muted">{formatAt(point.at)}</span>
        </p>
        <p className="text-note text-muted">{unit}</p>
      </div>
      {failed ? (
        <p role="status" className="text-muted">
          The chart could not be drawn. The table has the same values.
        </p>
      ) : (
        <div className="relative h-55 rounded-item tablet:h-65 desktop:h-70">
          <div ref={canvas} aria-hidden className="absolute inset-0" />
          {/* Lies over the drawing for keyboards and screen readers. The pointer goes through it. */}
          <div
            role="slider"
            tabIndex={0}
            aria-label={label}
            aria-valuemin={0}
            aria-valuemax={last}
            aria-valuenow={index}
            aria-valuetext={`${formatAt(point.at)}, ${formatValue(point.value)}`}
            onKeyDown={onKeyDown}
            onBlur={() => choose(null)}
            className="pointer-events-none absolute inset-0 rounded-item"
          />
        </div>
      )}
      <p className="text-note text-muted">
        Drawn with TradingView Lightweight Charts™. © TradingView, Inc.{' '}
        <a href="https://www.tradingview.com/" className="underline" rel="noreferrer">
          tradingview.com
        </a>
      </p>
    </div>
  );
}
