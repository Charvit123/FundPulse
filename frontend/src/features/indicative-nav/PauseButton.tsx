import { Pause, Play } from 'lucide-react';
import { Button } from '@/components/Button';

interface PauseButtonProps {
  paused: boolean;
  onChange: (paused: boolean) => void;
}

/** Stops the automatic updates of a page. */
export function PauseButton({ paused, onChange }: PauseButtonProps) {
  return (
    <Button
      variant="secondary"
      icon={paused ? Play : Pause}
      className="justify-self-start"
      onClick={() => onChange(!paused)}
    >
      {paused ? 'Resume updates' : 'Pause updates'}
    </Button>
  );
}
