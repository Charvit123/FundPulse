import clsx from 'clsx';
import { Activity, ArrowLeftRight, LayoutDashboard, Menu, Search } from 'lucide-react';
import { useState } from 'react';
import { Link, useLocation } from 'react-router';
import { dashboard, isActive, navGroups } from '@/app/navigation';
import { Dialog } from '@/components/Dialog';

const shortcuts = [
  { to: '/', label: 'Dashboard', icon: LayoutDashboard },
  { to: '/inav', label: 'Tracker', icon: Activity },
  { to: '/funds', label: 'Explore', icon: Search },
  { to: '/compare', label: 'Compare', icon: ArrowLeftRight },
];

const slot =
  'flex min-h-13 w-full flex-col items-center justify-center gap-0.5 rounded-tile text-note font-semibold';

/** Bottom bar for phones and tablets, and a sheet with every page. */
export function MobileNav() {
  const { pathname } = useLocation();
  const [open, setOpen] = useState(false);
  const close = () => setOpen(false);

  return (
    <>
      <nav
        aria-label="Main"
        className="fixed inset-x-0 bottom-0 z-10 border-t border-line bg-card px-1.5 pt-1.5 pb-[calc(0.375rem+env(safe-area-inset-bottom))] desktop:hidden"
      >
        <ul className="mx-auto grid max-w-2xl grid-cols-5">
          {shortcuts.map(({ to, label, icon: Icon }) => {
            const active = isActive(pathname, to);
            return (
              <li key={to}>
                <Link
                  to={to}
                  aria-current={active ? 'page' : undefined}
                  className={clsx(slot, active ? 'bg-chip text-ink' : 'text-muted')}
                >
                  <Icon className="size-5" aria-hidden />
                  {label}
                </Link>
              </li>
            );
          })}
          <li>
            <button
              type="button"
              aria-haspopup="dialog"
              onClick={() => setOpen(true)}
              className={clsx(slot, 'text-muted')}
            >
              <Menu className="size-5" aria-hidden />
              Menu
            </button>
          </li>
        </ul>
      </nav>
      <Dialog open={open} onClose={close} title="All pages">
        <nav aria-label="All pages" className="grid gap-4.5 tablet:grid-cols-2">
          {[{ label: 'Overview', items: [dashboard] }, ...navGroups].map((group) => (
            <section key={group.label}>
              <h3 className="px-3.5 text-note font-semibold text-muted">{group.label}</h3>
              <ul>
                {group.items.map(({ to, label, icon: Icon }) => {
                  const active = isActive(pathname, to);
                  return (
                    <li key={to}>
                      <Link
                        to={to}
                        onClick={close}
                        aria-current={active ? 'page' : undefined}
                        className={clsx(
                          'flex min-h-11 items-center gap-3 rounded-item px-3.5 font-semibold',
                          active && 'bg-chip',
                        )}
                      >
                        <Icon className="size-5 text-gain" aria-hidden />
                        {label}
                      </Link>
                    </li>
                  );
                })}
              </ul>
            </section>
          ))}
        </nav>
      </Dialog>
    </>
  );
}
