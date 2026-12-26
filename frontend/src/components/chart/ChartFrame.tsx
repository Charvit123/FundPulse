import type { KeyboardEvent, Ref } from 'react';

interface ChartFrameProps {
  /** The box to draw in. */
  ref: Ref<HTMLDivElement>;
  /** Names the chart for screen readers. */
  label: string;
  failed: boolean;
  /** The chosen place on the time axis, from 0 to `last`. */
  index: number;
  last: number;
  /** The date and values of that place. */
  valueText: string;
  /** Null when the reader leaves the chart. */
  onChoose: (index: number | null) => void;
}

/** The drawing area of a chart over time, with its keyboard control and the credit for the library. */
export function ChartFrame({
  ref,
  label,
  failed,
  index,
  last,
  valueText,
  onChoose,
}: ChartFrameProps) {
  const onKeyDown = (event: KeyboardEvent) => {
    const step = Math.max(1, Math.round((last + 1) / 20));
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
    onChoose(Math.min(last, Math.max(0, target)));
  };

  return (
    <>
      {failed ? (
        <p role="status" className="text-muted">
          The chart could not be drawn. The table has the same values.
        </p>
      ) : (
        <div className="relative h-55 rounded-item tablet:h-65 desktop:h-70">
          <div ref={ref} aria-hidden className="absolute inset-0" />
          {/* Lies over the drawing for keyboards and screen readers. The pointer goes through it. */}
          <div
            role="slider"
            tabIndex={0}
            aria-label={label}
            aria-valuemin={0}
            aria-valuemax={last}
            aria-valuenow={index}
            aria-valuetext={valueText}
            onKeyDown={onKeyDown}
            onBlur={() => onChoose(null)}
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
    </>
  );
}
