import clsx from 'clsx';
import { ChevronDown } from 'lucide-react';
import { useEffect, useId, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router';
import { dashboard, isActive, navGroups, type NavGroup } from '@/app/navigation';

const CLOSE_DELAY_MS = 150;

const itemLook = (active: boolean) =>
  clsx(
    'inline-flex min-h-10 items-center gap-1 rounded-full px-3.5 font-semibold transition-colors',
    active ? 'bg-action text-on-action' : 'text-muted hover:text-ink',
  );

/** Header menus for desktop. Smaller screens use MobileNav. */
export function PrimaryNav() {
  const { pathname, key } = useLocation();
  const dashboardActive = isActive(pathname, dashboard.to);
  return (
    // The key closes any open menu after navigation.
    <nav key={key} aria-label="Main" className="flex gap-1 max-desktop:hidden">
      <Link
        to={dashboard.to}
        aria-current={dashboardActive ? 'page' : undefined}
        className={itemLook(dashboardActive)}
      >
        {dashboard.label}
      </Link>
      {navGroups.map((group) => (
        <Menu key={group.label} group={group} pathname={pathname} />
      ))}
    </nav>
  );
}

/** Opens by click, Enter or hover. A click keeps it open after the pointer leaves. */
function Menu({ group, pathname }: { group: NavGroup; pathname: string }) {
  const [state, setState] = useState<'closed' | 'hovered' | 'pinned'>('closed');
  const panelId = useId();
  const root = useRef<HTMLDivElement>(null);
  const button = useRef<HTMLButtonElement>(null);
  const closeTimer = useRef<number>(undefined);
  const open = state !== 'closed';

  useEffect(() => {
    if (!open) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== 'Escape') return;
      if (root.current?.contains(document.activeElement)) button.current?.focus();
      setState('closed');
    };
    const onPointerDown = (event: PointerEvent) => {
      if (!root.current?.contains(event.target as Node)) setState('closed');
    };
    document.addEventListener('keydown', onKeyDown);
    document.addEventListener('pointerdown', onPointerDown);
    return () => {
      document.removeEventListener('keydown', onKeyDown);
      document.removeEventListener('pointerdown', onPointerDown);
    };
  }, [open]);

  useEffect(() => () => window.clearTimeout(closeTimer.current), []);

  return (
    <div
      ref={root}
      className="relative"
      onPointerEnter={(event) => {
        window.clearTimeout(closeTimer.current);
        if (event.pointerType === 'mouse') setState((now) => (now === 'closed' ? 'hovered' : now));
      }}
      onPointerLeave={() => {
        closeTimer.current = window.setTimeout(
          () => setState((now) => (now === 'hovered' ? 'closed' : now)),
          CLOSE_DELAY_MS,
        );
      }}
      onBlur={(event) => {
        if (event.relatedTarget && !event.currentTarget.contains(event.relatedTarget)) {
          setState('closed');
        }
      }}
    >
      <button
        ref={button}
        type="button"
        aria-expanded={open}
        aria-controls={open ? panelId : undefined}
        onClick={() => setState((now) => (now === 'pinned' ? 'closed' : 'pinned'))}
        className={itemLook(group.items.some((item) => isActive(pathname, item.to)))}
      >
        {group.label}
        <ChevronDown
          className={clsx('size-4 transition-transform', open && 'rotate-180')}
          aria-hidden
        />
      </button>
      {open && (
        <ul
          id={panelId}
          className="menu-enter absolute top-full left-0 mt-2 grid w-80 gap-0.5 rounded-card border border-line bg-card p-2 shadow-menu"
        >
          {group.items.map(({ to, label, purpose, icon: Icon }) => {
            const active = isActive(pathname, to);
            return (
              <li key={to}>
                <Link
                  to={to}
                  aria-current={active ? 'page' : undefined}
                  className={clsx(
                    'flex gap-3 rounded-item p-3 transition-colors hover:bg-chip',
                    active && 'bg-chip',
                  )}
                >
                  <Icon className="mt-px size-5 shrink-0 text-gain" aria-hidden />
                  <span>
                    <span className="block font-semibold">{label}</span>
                    <span className="block text-note text-muted">{purpose}</span>
                  </span>
                </Link>
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}
