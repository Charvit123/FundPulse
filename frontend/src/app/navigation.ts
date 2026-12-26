import {
  Activity,
  ArrowLeftRight,
  ChartLine,
  ChartPie,
  Gauge,
  Layers,
  LayoutDashboard,
  Search,
  Store,
  Target,
  Wallet,
  type LucideIcon,
} from 'lucide-react';

export interface NavItem {
  to: string;
  label: string;
  /** One sentence on what the page answers. */
  purpose: string;
  icon: LucideIcon;
}

export interface NavGroup {
  label: string;
  description: string;
  items: readonly NavItem[];
}

export const dashboard: NavItem = {
  to: '/',
  label: 'Dashboard',
  purpose: 'What is moving today, and how current the data is.',
  icon: LayoutDashboard,
};

/** The menu from docs/UI_UX_SPECIFICATION.md section 4.1. The header, footer and routes all use it. */
export const navGroups: readonly NavGroup[] = [
  {
    label: 'Estimates',
    description: 'How funds may be moving today, worked out from the stocks they hold.',
    items: [
      {
        to: '/inav',
        label: 'Indicative NAV Tracker',
        purpose:
          "Estimated movement today, from delayed stock prices and each fund's latest disclosed portfolio.",
        icon: Activity,
      },
      {
        to: '/accuracy',
        label: 'iNAV Accuracy',
        purpose: 'How close past estimates came to the official NAV.',
        icon: Target,
      },
    ],
  },
  {
    label: 'Funds',
    description: 'Published facts about each scheme, with their dates and sources.',
    items: [
      {
        to: '/funds',
        label: 'Explore Mutual Funds',
        purpose: 'Search and filter schemes by name, AMC, category, plan and option.',
        icon: Search,
      },
      {
        to: '/performance',
        label: 'Historical Performance',
        purpose: 'Past returns from official NAV, over the same dates for every fund.',
        icon: ChartLine,
      },
      {
        to: '/holdings',
        label: 'Fund Holdings',
        purpose: 'What each fund held on its latest disclosure date.',
        icon: Wallet,
      },
      {
        to: '/risk',
        label: 'Risk & Analytics',
        purpose: 'How widely returns varied and how far funds fell, with the assumptions used.',
        icon: Gauge,
      },
    ],
  },
  {
    label: 'Compare',
    description: 'Put up to five funds side by side, without scores or winners.',
    items: [
      {
        to: '/compare',
        label: 'Fund Comparison',
        purpose: 'Up to five funds on the same dates.',
        icon: ArrowLeftRight,
      },
      {
        to: '/overlap',
        label: 'Stock Overlap',
        purpose: 'How much of two disclosed portfolios is in the same stocks.',
        icon: Layers,
      },
    ],
  },
  {
    label: 'Market',
    description: 'The wider picture by category and sector.',
    items: [
      {
        to: '/market',
        label: 'Market Overview',
        purpose: "Today's session, category returns and estimated movers.",
        icon: Store,
      },
      {
        to: '/sectors',
        label: 'Sector Analysis',
        purpose: 'Which sectors funds hold, and how that changed between disclosures.',
        icon: ChartPie,
      },
    ],
  },
];

export interface ReferencePage {
  to: string;
  label: string;
  purpose: string;
}

export const referencePages: readonly ReferencePage[] = [
  {
    to: '/methodology',
    label: 'Methodology',
    purpose: 'How each figure is calculated, with examples and limits.',
  },
  {
    to: '/data-sources',
    label: 'Data sources',
    purpose: 'Where each kind of data comes from, how often it changes and how old it is.',
  },
  { to: '/disclaimer', label: 'Disclaimer', purpose: 'What FundPulse is, and what it is not.' },
  {
    to: '/privacy',
    label: 'Privacy',
    purpose: 'What information this site does and does not use.',
  },
];

export function isActive(pathname: string, to: string): boolean {
  return to === '/' ? pathname === '/' : pathname === to || pathname.startsWith(`${to}/`);
}
