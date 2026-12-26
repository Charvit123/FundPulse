import { useEffect, useEffectEvent, useRef, useState } from 'react';
import { ChartFrame } from './ChartFrame';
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
      <ChartFrame
        ref={canvas}
        label={label}
        failed={failed}
        index={index}
        last={last}
        valueText={`${formatAt(point.at)}, ${formatValue(point.value)}`}
        onChoose={choose}
      />
    </div>
  );
}
