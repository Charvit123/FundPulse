import {
  cloneElement,
  useEffect,
  useId,
  useLayoutEffect,
  useRef,
  useState,
  type ReactElement,
} from 'react';

interface TooltipProps {
  /** A short explanation. Never the only place for a date, a warning or the disclaimer. */
  content: string;
  /** One element that can receive focus, such as a button. */
  children: ReactElement<{ 'aria-describedby'?: string }>;
}

const GAP = 8;
const HIDE_DELAY_MS = 120;

/** Opens on hover and focus, stays open while the pointer is on it, and closes with Escape. */
export function Tooltip({ content, children }: TooltipProps) {
  const id = useId();
  const [open, setOpen] = useState(false);
  const anchor = useRef<HTMLSpanElement>(null);
  const tip = useRef<HTMLSpanElement>(null);
  const hideTimer = useRef<number>(undefined);

  const show = () => {
    window.clearTimeout(hideTimer.current);
    setOpen(true);
  };
  const hideSoon = () => {
    window.clearTimeout(hideTimer.current);
    hideTimer.current = window.setTimeout(() => setOpen(false), HIDE_DELAY_MS);
  };

  useLayoutEffect(() => {
    if (!open || !anchor.current || !tip.current) return;
    const box = tip.current;
    // The browser's top layer keeps the tip above dialogs and outside scrolling tables.
    if ('showPopover' in box) box.showPopover();
    const target = anchor.current.getBoundingClientRect();
    const size = box.getBoundingClientRect();
    const left = target.left + target.width / 2 - size.width / 2;
    const above = target.top - size.height - GAP;
    box.style.left = `${Math.max(GAP, Math.min(left, window.innerWidth - size.width - GAP))}px`;
    box.style.top = `${above >= GAP ? above : target.bottom + GAP}px`;
  }, [open, content]);

  useEffect(() => {
    if (!open) return;
    const close = () => setOpen(false);
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') close();
    };
    document.addEventListener('keydown', onKeyDown);
    window.addEventListener('scroll', close, { capture: true, passive: true });
    return () => {
      document.removeEventListener('keydown', onKeyDown);
      window.removeEventListener('scroll', close, { capture: true });
    };
  }, [open]);

  useEffect(() => () => window.clearTimeout(hideTimer.current), []);

  return (
    <span
      ref={anchor}
      className="inline-flex"
      onPointerEnter={show}
      onPointerLeave={hideSoon}
      onFocus={show}
      onBlur={hideSoon}
    >
      {cloneElement(children, { 'aria-describedby': open ? id : undefined })}
      {open && (
        <span
          ref={tip}
          id={id}
          role="tooltip"
          popover="manual"
          className="menu-enter fixed inset-auto m-0 w-max max-w-72 rounded-item bg-ink px-3 py-2 text-left text-note font-semibold whitespace-normal text-page"
        >
          {content}
        </span>
      )}
    </span>
  );
}
