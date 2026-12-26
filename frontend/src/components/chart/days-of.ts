import type { ChartLine } from './draw-lines';

/** Every day on which any line has a point, oldest first. */
export const daysOf = (lines: readonly ChartLine[]): string[] =>
  [...new Set(lines.flatMap(({ points }) => points.map(({ at }) => at)))].sort();
