/** Adds texts with four decimals as whole numbers, so that no binary fraction gets in. */
export function addPercents(percents: readonly string[]): string {
  const units = percents.reduce((sum, percent) => sum + Math.round(Number(percent) * 10_000), 0);
  return (units / 10_000).toFixed(4);
}
