import type { ChartPoint } from '@/components/chart/draw-chart';
import type { EstimatePoint } from './estimate-data';

/** Three missed estimates at the usual five minutes. */
const LONGEST_STEP_MS = 15 * 60_000;

/** Leaves out withheld estimates, and marks the points that follow one or a long time without any. */
export function toChartPoints(points: readonly EstimatePoint[]): ChartPoint[] {
  const shown: ChartPoint[] = [];
  let previous: EstimatePoint | undefined;
  for (const point of points) {
    if (point.changePercent !== null) {
      const afterGap =
        previous !== undefined &&
        (previous.changePercent === null ||
          Date.parse(point.valuationAt) - Date.parse(previous.valuationAt) > LONGEST_STEP_MS);
      shown.push({ at: point.valuationAt, value: point.changePercent, afterGap });
    }
    previous = point;
  }
  return shown;
}
