import { Moon, Sun } from 'lucide-react';
import { flushSync } from 'react-dom';
import { chooseTheme, useTheme } from '@/lib/theme';
import { IconButton } from './Button';

export function ThemeSwitch() {
  const next = useTheme() === 'dark' ? 'light' : 'dark';

  const change = () => {
    const apply = () => flushSync(() => chooseTheme(next));
    if ('startViewTransition' in document) document.startViewTransition(apply);
    else apply();
  };

  return (
    <IconButton
      icon={next === 'dark' ? Moon : Sun}
      label={`Switch to the ${next} theme`}
      onClick={change}
      className="motion-safe:hover:rotate-12"
    />
  );
}
