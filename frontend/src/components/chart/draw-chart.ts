import {
  AreaSeries,
  createChart,
  LineStyle,
  type Time,
  type UTCTimestamp,
  type IChartApi,
  type AreaData,
  type ISeriesApi,
  type WhitespaceData,
} from 'lightweight-charts';
import { formatIstTime } from '@/lib/format';

export interface ChartPoint {
  /** A day such as "2026-12-24", or a time such as "2026-12-24T05:15:00Z". All points of a chart have the same kind. */
  at: string;
  /** The decimal text from the API. It becomes a number only to place the point. */
  value: string;
  /** Set when values are missing just before this point, so that no line leads to it. */
  afterGap?: boolean;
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
const FIVE_MINUTES_MS = 5 * 60_000;

const isDay = (at: string) => at.length === 10;
const toTime = (at: string): Time => (isDay(at) ? at : ((Date.parse(at) / 1000) as UTCTimestamp));

/** Cuts the points where values are missing, for days longer than holidays explain, so that no line joins them. */
export function splitAtGaps(points: readonly ChartPoint[]): ChartPoint[][] {
  const parts: ChartPoint[][] = [];
  let previous = -Infinity;
  for (const point of points) {
    const time = Date.parse(point.at);
    if (point.afterGap || time - previous > MAX_GAP_DAYS * DAY_MS) parts.push([]);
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

/** The moments between two points that have no value. */
function emptyTimes(from: string, to: string): Time[] {
  if (isDay(from)) return weekdaysBetween(from, to);
  const times: Time[] = [];
  for (
    let time = Date.parse(from) + FIVE_MINUTES_MS;
    time < Date.parse(to);
    time += FIVE_MINUTES_MS
  )
    times.push((time / 1000) as UTCTimestamp);
  return times;
}

/** The point closest to a day or time. The pointer can be in a gap, where no point is. */
export function nearestPoint(points: readonly ChartPoint[], at: string | number): number {
  const time = typeof at === 'number' ? at * 1000 : Date.parse(at);
  const after = points.findIndex((point) => Date.parse(point.at) >= time);
  if (after <= 0) return after === 0 ? 0 : points.length - 1;
  const isCloserToEarlier =
    time - Date.parse(points[after - 1]!.at) < Date.parse(points[after]!.at) - time;
  return isCloserToEarlier ? after - 1 : after;
}

/** An empty chart in the style of the page, and a function that reads a colour of the active theme. */
export function createStyledChart(
  container: HTMLElement,
  formatNumber: (value: number) => string,
): { chart: IChartApi; color: (name: string) => string } {
  const style = getComputedStyle(container);
  const color = (name: string) => style.getPropertyValue(name).trim();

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
      timeVisible: true,
      // Null leaves days to the library. It would show times in UTC.
      tickMarkFormatter: (time: Time) =>
        typeof time === 'number' ? formatIstTime(new Date(time * 1000)).slice(0, 5) : null,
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
  return { chart, color };
}

/** Draws on a canvas, which cannot use CSS variables. So it must be drawn again when the theme changes. */
export function drawChart(container: HTMLElement, options: DrawOptions): ChartHandle {
  const { points, formatNumber, zeroLine, onHover } = options;
  const { chart, color } = createStyledChart(container, formatNumber);
  const line = color('--fp-series-1');
  const transparent = `${line}00`;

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
      // A single value has no line.
      pointMarkersVisible: part.length === 1,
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
      ...part.map(({ at, value }) => ({ time: toTime(at), value: Number(value) })),
      ...(next ? emptyTimes(part.at(-1)!.at, next.at).map((time) => ({ time })) : []),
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
    if (sourceEvent || !time) onHover(time ? nearestPoint(points, time as string | number) : null);
  });

  return {
    show: (index) => {
      const point = index === null ? undefined : points[index];
      if (point) {
        chart.setCrosshairPosition(Number(point.value), toTime(point.at), seriesOfPoint[index!]!);
      } else {
        chart.clearCrosshairPosition();
      }
    },
    remove: () => chart.remove(),
  };
}
