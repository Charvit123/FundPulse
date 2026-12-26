import { Link } from 'react-router';
import { dashboard, navGroups, referencePages } from '@/app/navigation';
import { designSystemEnabled } from '@/lib/env';

const pages = [dashboard, ...navGroups.flatMap((group) => group.items)];
const reference = [
  ...referencePages,
  ...(designSystemEnabled ? [{ to: '/design-system', label: 'Design system' }] : []),
];

/** Lists every page, so nothing can be reached only through a menu. */
export function Footer() {
  return (
    <footer className="shell mt-9 pb-9 text-note text-muted max-desktop:pb-28">
      <div className="grid gap-3 border-t border-line pt-5">
        <FooterLinks label="Pages" links={pages} />
        <FooterLinks label="About the data" links={reference} />
        <p className="max-w-[92ch]">
          FundPulse is an information product. It does not sell funds, place orders or give personal
          financial advice. Mutual fund investments are subject to market risks. Read all scheme
          related documents carefully.
        </p>
      </div>
    </footer>
  );
}

function FooterLinks({ label, links }: { label: string; links: { to: string; label: string }[] }) {
  return (
    <nav aria-label={label}>
      <ul className="flex flex-wrap gap-x-5 gap-y-1">
        {links.map((link) => (
          <li key={link.to}>
            <Link to={link.to} className="inline-flex min-h-6 items-center hover:text-ink">
              {link.label}
            </Link>
          </li>
        ))}
      </ul>
    </nav>
  );
}
