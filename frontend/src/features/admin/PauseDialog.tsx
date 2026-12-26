import { Pause } from 'lucide-react';
import { useState, type SyntheticEvent } from 'react';
import { Button } from '@/components/Button';
import { Dialog } from '@/components/Dialog';
import { TextField } from '@/components/Field';
import { failureText } from './describe-operations';
import { useSetPause } from './use-admin';

/** Both price jobs use the same source, so the server pauses them together. */
export function PauseDialog({ job, onClose }: { job: string; onClose: () => void }) {
  const setPause = useSetPause();
  const [reason, setReason] = useState('');
  const isNav = job === 'OFFICIAL_NAV';

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    setPause.mutate({ job, reason }, { onSuccess: onClose });
  };

  return (
    <Dialog
      open
      onClose={onClose}
      title={isNav ? 'Pause official NAVs' : 'Pause all stock price jobs'}
    >
      <form onSubmit={submit} className="grid max-w-xl gap-4">
        <p className="text-muted">
          {isNav
            ? 'No NAVs are fetched until someone resumes the schedule. Visitors keep seeing the NAVs that are stored.'
            : 'No prices are fetched until someone resumes the schedule, during the day or after it. Visitors see the prices become stale.'}{' '}
          A run in progress still ends.
        </p>
        <TextField
          label="Reason"
          hint="Shown to other operators and kept in the audit log. Do not write passwords or keys here."
          required
          maxLength={200}
          value={reason}
          onChange={(event) => setReason(event.target.value)}
        />
        {setPause.isError && (
          <p role="alert" className="font-semibold text-loss">
            {failureText(setPause.error)}
          </p>
        )}
        <div className="flex flex-wrap gap-3">
          <Button type="submit" icon={Pause} disabled={setPause.isPending || !reason.trim()}>
            Pause
          </Button>
          <Button variant="quiet" onClick={onClose}>
            Cancel
          </Button>
        </div>
      </form>
    </Dialog>
  );
}
