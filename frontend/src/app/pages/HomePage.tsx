import { ArrowRight } from 'lucide-react';
import { Link } from 'react-router';
import { dashboard, navGroups } from '@/app/navigation';
import { Card, CardHeader } from '@/components/Card';
import { PageContainer } from '@/components/Page';
import { Dashboard } from '@/features/market-overview/Dashboard';

export function HomePage() {
  return (
    <PageContainer
      title={dashboard.label}
      heading="Mutual funds at a glance"
      purpose={dashboard.purpose}
    >
      <Dashboard whenEmpty={<SectionLinks />} />
    </PageContainer>
  );
}

/** Introduces each section until fund data exists. */
function SectionLinks() {
  return (
    <div className="stagger grid gap-4.5 tablet:grid-cols-2">
      {navGroups.map((group) => (
        <Card key={group.label} lift>
          <CardHeader title={group.label} description={group.description} />
          <ul>
            {group.items.map(({ to, label, purpose, icon: Icon }) => (
              <li key={to} className="border-t border-line first:border-t-0">
                <Link
                  to={to}
                  className="group flex items-center gap-3.5 rounded-item py-3 transition-transform duration-250 motion-safe:hover:translate-x-1"
                >
                  <span className="grid size-10 shrink-0 place-items-center rounded-item bg-chip text-gain">
                    <Icon className="size-5" aria-hidden />
                  </span>
                  <span className="min-w-0 flex-1">
                    <span className="block font-semibold">{label}</span>
                    <span className="block text-note text-muted">{purpose}</span>
                  </span>
                  <ArrowRight
                    className="size-5 shrink-0 text-muted transition-colors group-hover:text-ink"
                    aria-hidden
                  />
                </Link>
              </li>
            ))}
          </ul>
        </Card>
      ))}
    </div>
  );
}
