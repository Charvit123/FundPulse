import {
  AreaSeries,
  createChart,
  LineStyle,
  type AreaData,
  type ISeriesApi,
  type WhitespaceData,
} from 'lightweight-charts';

export interface ChartPoint {
  /** A day such as "2026-12-24". */
  day: string;
  /** The decimal text from the API. It becomes a number only to place the point. */
  value: string;
}

export interface ChartHandle {
  /** Moves the crosshair to a point, or removes it. */
  show: (index: number | null) => void;
  remove: () => void;
}

interface DrawOptions {
  points: readonly ChartPoint[];
  /** For axis labels. */
  formatNumber: (value: number) => string;
  /** Always shows zero, with a line. For values that can be negative. */
  zeroLine: boolean;
  /** The point under the pointer, or null when there is none. */
  onHover: (index: number | null) => void;
}

/** Longer than any usual run of holidays. The backend uses the same limit for returns. */
const MAX_GAP_DAYS = 6;
const DAY_MS = 86_400_000;

/** Cuts the points where NAVs are missing for longer than holidays explain, so that no line joins them. */
export function splitAtGaps(points: readonly ChartPoint[]): ChartPoint[][] {
  const parts: ChartPoint[][] = [];
  let previous = -Infinity;
  for (const point of points) {
    const time = Date.parse(point.day);
    if (time - previous > MAX_GAP_DAYS * DAY_MS) parts.push([]);
    parts.at(-1)!.push(point);
    previous = time;
  }
  return parts;
}

/** The weekdays between two days, so that a gap takes up space on the time axis. */
export function weekdaysBetween(from: string, to: string): string[] {
  const days: string[] = [];
  for (let time = Date.parse(from) + DAY_MS; time < Date.parse(to); time += DAY_MS) {
    const day = new Date(time);
    if (day.getUTCDay() % 6 !== 0) days.push(day.toISOString().slice(0, 10));
  }
  return days;
}

/** The point closest to a day. The pointer can be in a gap, where no point is. */
export function nearestPoint(points: readonly ChartPoint[], day: string): number {
  const after = points.findIndex((point) => point.day >= day);
  if (after <= 0) return after === 0 ? 0 : points.length - 1;
  const time = Date.parse(day);
  const isCloserToEarlier =
    time - Date.parse(points[after - 1]!.day) < Date.parse(points[after]!.day) - time;
  return isCloserToEarlier ? after - 1 : after;
}

/** Draws on a canvas, which cannot use CSS variables. So it must be drawn again when the theme changes. */
export function drawChart(container: HTMLElement, options: DrawOptions): ChartHandle {
  const { points, formatNumber, zeroLine, onHover } = options;
  const style = getComputedStyle(container);
  const color = (name: string) => style.getPropertyValue(name).trim();
  const line = color('--fp-series-1');
  const transparent = `${line}00`;

  const chart = createChart(container, {
    autoSize: true,
    layout: {
      background: { color: 'transparent' },
      textColor: color('--fp-muted'),
      fontFamily: style.fontFamily,
      fontSize: 13,
      // LineChart has the credit and the link as text.
      attributionLogo: false,
    },
    grid: { vertLines: { visible: false }, horzLines: { color: color('--fp-line') } },
    rightPriceScale: { borderVisible: false },
    timeScale: {
      borderVisible: false,
      fixLeftEdge: true,
      fixRightEdge: true,
      minBarSpacing: 0.001,
    },
    crosshair: {
      vertLine: { color: color('--fp-muted'), labelVisible: false },
      horzLine: { visible: false, labelVisible: false },
    },
    localization: { locale: 'en-GB', priceFormatter: formatNumber },
    // The page scrolls over the chart, and the period buttons choose what is shown.
    handleScroll: false,
    handleScale: false,
  });

  const parts = splitAtGaps(points);
  const seriesOfPoint: ISeriesApi<'Area'>[] = [];
  parts.forEach((part, index) => {
    const series = chart.addSeries(AreaSeries, {
      lineColor: line,
      lineWidth: 3,
      topColor: zeroLine ? transparent : `${line}40`,
      bottomColor: transparent,
      priceLineVisible: false,
      lastValueVisible: false,
      ...(zeroLine && {
        autoscaleInfoProvider: (
          original: () => { priceRange: { minValue: number; maxValue: number } | null } | null,
        ) => {
          const range = original()?.priceRange;
          return range
            ? {
                priceRange: {
                  minValue: Math.min(0, range.minValue),
                  maxValue: Math.max(0, range.maxValue),
                },
              }
            : null;
        },
      }),
    });
    const next = parts[index + 1]?.[0];
    const data: (AreaData | WhitespaceData)[] = [
      ...part.map(({ day, value }) => ({ time: day, value: Number(value) })),
      ...(next ? weekdaysBetween(part.at(-1)!.day, next.day).map((time) => ({ time })) : []),
    ];
    series.setData(data);
    part.forEach(() => seriesOfPoint.push(series));
    if (zeroLine && index === 0) {
      series.createPriceLine({
        price: 0,
        color: color('--fp-muted'),
        lineWidth: 1,
        lineStyle: LineStyle.Solid,
        axisLabelVisible: false,
      });
    }
  });
  chart.timeScale().fitContent();

  chart.subscribeCrosshairMove(({ time, sourceEvent }) => {
    // With a time but no event, the crosshair was moved by show().
    if (sourceEvent || !time) onHover(time ? nearestPoint(points, time as string) : null);
  });

  return {
    show: (index) => {
      const point = index === null ? undefined : points[index];
      if (point) {
        chart.setCrosshairPosition(Number(point.value), point.day, seriesOfPoint[index!]!);
      } else {
        chart.clearCrosshairPosition();
      }
    },
    remove: () => chart.remove(),
  };
}
