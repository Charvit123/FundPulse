import { useEffect, useEffectEvent, useMemo, useRef, useState } from 'react';
import { formatDay } from '@/lib/format';
import { useTheme } from '@/lib/theme';
import { ChartFrame } from './ChartFrame';
import { daysOf } from './days-of';
import type { ChartHandle } from './draw-chart';
import type { ChartLine } from './draw-lines';

export interface NamedLine extends ChartLine {
  name: string;
}

interface MultiLineChartProps {
  /** Names the chart for screen readers. */
  label: string;
  /** At least one. Keep the same array while nothing changes, because a new one is drawn again. */
  lines: readonly NamedLine[];
  formatValue: (value: string) => string;
  formatNumber: (value: number) => string;
}

/**
 * Several series over time on one axis. The legend above it has the exact values of the chosen day, so colour is never
 * the only way to tell the lines apart. The caller must offer the same values as a table.
 */
export function MultiLineChart({ label, lines, formatValue, formatNumber }: MultiLineChartProps) {
  const canvas = useRef<HTMLDivElement>(null);
  const chart = useRef<ChartHandle>(null);
  const [chosen, setChosen] = useState<number | null>(null);
  const [failed, setFailed] = useState(false);
  const theme = useTheme();
  const formatAxis = useEffectEvent((value: number) => formatNumber(value));
  const days = useMemo(() => daysOf(lines), [lines]);
  const values = useMemo(
    () => lines.map(({ points }) => new Map(points.map(({ at, value }) => [at, value]))),
    [lines],
  );

  useEffect(() => {
    let active = true;
    // Loaded only when a chart is shown, because the library is larger than the rest of a page.
    import('./draw-lines')
      .then(({ drawLines }) => {
        if (!active || !canvas.current) return;
        chart.current = drawLines(canvas.current, {
          lines,
          days,
          formatNumber: (value) => formatAxis(value),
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
  }, [lines, days, theme]);

  const last = days.length - 1;
  const index = Math.min(chosen ?? last, last);
  const day = days[index]!;
  const valueOf = (line: number) => {
    const value = values[line]!.get(day);
    return value === undefined ? 'No NAV that day' : formatValue(value);
  };

  return (
    <div className="grid gap-3">
      <p className="text-muted">{formatDay(day)}</p>
      <ul className="flex flex-wrap gap-x-7 gap-y-2.5">
        {lines.map(({ id, name, colorToken }, line) => (
          <li key={id} className="flex min-w-0 items-start gap-2.5">
            <span
              className="mt-2 h-1 w-5 shrink-0 rounded-full"
              style={{ background: `var(${colorToken})` }}
              aria-hidden
            />
            <span className="min-w-0">
              <span className="block text-note text-muted">{name}</span>
              <span className="text-movement font-semibold">{valueOf(line)}</span>
            </span>
          </li>
        ))}
      </ul>
      <ChartFrame
        ref={canvas}
        label={label}
        failed={failed}
        index={index}
        last={last}
        valueText={`${formatDay(day)}. ${lines
          .map(({ name }, line) => `${name}: ${valueOf(line)}`)
          .join('. ')}`}
        onChoose={(next) => {
          setChosen(next);
          chart.current?.show(next);
        }}
      />
    </div>
  );
}
