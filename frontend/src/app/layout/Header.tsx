import clsx from 'clsx';
import { Search } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { Brand } from '@/components/Brand';
import { IconButton } from '@/components/Button';
import { Dialog } from '@/components/Dialog';
import { ThemeSwitch } from '@/components/ThemeSwitch';
import { MarketStatusStrip } from '@/features/market-data/MarketStatusStrip';
import { FundSearch } from './FundSearch';
import { PrimaryNav } from './PrimaryNav';

function useScrolled(): boolean {
  const [scrolled, setScrolled] = useState(false);
  useEffect(() => {
    const update = () => setScrolled(window.scrollY > 8);
    update();
    window.addEventListener('scroll', update, { passive: true });
    return () => window.removeEventListener('scroll', update);
  }, []);
  return scrolled;
}

/** Stays in view, so the price time does too. On very short screens it scrolls away instead. */
export function Header() {
  const scrolled = useScrolled();
  const [searching, setSearching] = useState(false);
  const closeSearch = () => setSearching(false);

  return (
    <header
      className={clsx(
        'z-10 border-b transition-colors duration-300 [@media(min-height:600px)]:sticky [@media(min-height:600px)]:top-0',
        scrolled ? 'border-line bg-page/90 backdrop-blur-md' : 'border-transparent',
      )}
    >
      <div className="shell pb-2">
        <div className="flex h-18 items-center gap-3 desktop:gap-5">
          <Link to="/" aria-label="FundPulse, dashboard" className="rounded-item">
            <Brand />
          </Link>
          <PrimaryNav />
          <FundSearch className="ml-auto w-60 max-desktop:hidden" />
          <IconButton
            icon={Search}
            label="Search funds or AMCs"
            aria-haspopup="dialog"
            onClick={() => setSearching(true)}
            className="ml-auto desktop:hidden"
          />
          <ThemeSwitch />
        </div>
        <MarketStatusStrip />
      </div>
      <Dialog open={searching} onClose={closeSearch} title="Search">
        <FundSearch onSearch={closeSearch} />
      </Dialog>
    </header>
  );
}
