const WIDTH = 96;
const HEIGHT = 30;
const EDGE = 3;

/**
 * The course of one day as a small line, with zero as a thin line. Missing values stay open. It is decoration, because
 * the movement beside it is text.
 */
export function Sparkline({ course }: { course: readonly (string | null)[] }) {
  const values = course.map((percent) => (percent === null ? null : Number(percent)));
  const known = values.filter((value) => value !== null);
  if (known.length < 2) return null;
  const low = Math.min(0, ...known);
  const high = Math.max(0, ...known);
  const x = (index: number) => (index / (values.length - 1)) * (WIDTH - 2 * EDGE) + EDGE;
  const y = (value: number) => EDGE + ((high - value) / (high - low || 1)) * (HEIGHT - 2 * EDGE);
  const path = values
    .map((value, index) => {
      if (value === null) return '';
      const isStart = index === 0 || values[index - 1] === null;
      return `${isStart ? 'M' : 'L'}${x(index).toFixed(1)} ${y(value).toFixed(1)}`;
    })
    .join('');
  return (
    <svg viewBox={`0 0 ${WIDTH} ${HEIGHT}`} className="h-7.5 w-24 shrink-0" aria-hidden>
      <line x1="0" x2={WIDTH} y1={y(0)} y2={y(0)} stroke="var(--fp-line)" strokeWidth="1" />
      <path
        d={path}
        fill="none"
        stroke="currentColor"
        strokeWidth="2"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  );
}
