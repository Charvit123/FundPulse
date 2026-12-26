import { LineSeries, type ISeriesApi } from 'lightweight-charts';
import {
  createStyledChart,
  nearestPoint,
  splitAtGaps,
  type ChartHandle,
  type ChartPoint,
} from './draw-chart';

export interface ChartLine {
  id: string;
  /** Name of a colour token, such as "--fp-series-2". */
  colorToken: string;
  /** At least one, oldest first, with days and not times. */
  points: readonly ChartPoint[];
}

interface DrawLinesOptions {
  lines: readonly ChartLine[];
  /** Every day on which any line has a point, oldest first. */
  days: readonly string[];
  formatNumber: (value: number) => string;
  /** The day under the pointer as an index of `days`, or null when there is none. */
  onHover: (index: number | null) => void;
}

/** Several lines on one axis. Long gaps stay open, as in a chart with one line. */
export function drawLines(container: HTMLElement, options: DrawLinesOptions): ChartHandle {
  const { lines, days, formatNumber, onHover } = options;
  const { chart, color } = createStyledChart(container, formatNumber);
  const asPoints = days.map((at) => ({ at, value: '' }));
  const seriesOfDay = new Map<string, { series: ISeriesApi<'Line'>; value: number }>();

  for (const { colorToken, points } of lines) {
    for (const part of splitAtGaps(points)) {
      const series = chart.addSeries(LineSeries, {
        color: color(colorToken),
        lineWidth: 2,
        priceLineVisible: false,
        lastValueVisible: false,
        pointMarkersVisible: part.length === 1,
      });
      series.setData(part.map(({ at, value }) => ({ time: at, value: Number(value) })));
      for (const { at, value } of part) seriesOfDay.set(at, { series, value: Number(value) });
    }
  }
  chart.timeScale().fitContent();

  chart.subscribeCrosshairMove(({ time, sourceEvent }) => {
    // With a time but no event, the crosshair was moved by show().
    if (sourceEvent || !time) onHover(time ? nearestPoint(asPoints, time as string) : null);
  });

  return {
    show: (index) => {
      const day = index === null ? undefined : days[index];
      const target = day && seriesOfDay.get(day);
      if (target) chart.setCrosshairPosition(target.value, day, target.series);
      else chart.clearCrosshairPosition();
    },
    remove: () => chart.remove(),
  };
}
