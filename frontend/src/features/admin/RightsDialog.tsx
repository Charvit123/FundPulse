import { Save } from 'lucide-react';
import { useState, type ReactNode, type SyntheticEvent } from 'react';
import { Button } from '@/components/Button';
import { Dialog } from '@/components/Dialog';
import { TextField } from '@/components/Field';
import { RIGHTS, type Provider, type UsageRight } from './admin-data';
import { failureText, rightName } from './describe-operations';
import { useRecordRights } from './use-admin';

const effects: Record<UsageRight, string> = {
  STORE: 'Data may be fetched and kept.',
  DISPLAY: 'Visitors can see the data.',
  DERIVE: 'Returns and estimates may be calculated from it.',
  REDISTRIBUTE: 'Recorded only. No feature uses it yet.',
  COMMERCIAL: 'Recorded only. No feature uses it yet.',
};

/** This opens or closes real data on the public site, so it asks for the evidence and a confirmation. */
export function RightsDialog({ provider, onClose }: { provider: Provider; onClose: () => void }) {
  const record = useRecordRights();
  const [rights, setRights] = useState<readonly UsageRight[]>(provider.rights);
  const [endOn, setEndOn] = useState(provider.rightsEndOn ?? '');
  const [evidence, setEvidence] = useState(provider.evidenceUrl ?? '');
  const [confirmed, setConfirmed] = useState(false);

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    record.mutate(
      {
        code: provider.code,
        rights,
        rightsEndOn: endOn || null,
        evidenceUrl: evidence || null,
      },
      { onSuccess: onClose },
    );
  };

  return (
    <Dialog open onClose={onClose} title={`Recorded rights: ${provider.name}`}>
      <form onSubmit={submit} className="grid max-w-2xl gap-5">
        <p className="text-muted">
          Record only what a contract or a written permission allows. The change works at once, and
          your username is kept with it.
        </p>
        <fieldset className="grid gap-1">
          <legend className="mb-1 text-note font-semibold text-muted">Rights</legend>
          {RIGHTS.map((right) => (
            <Check
              key={right}
              checked={rights.includes(right)}
              onChange={(checked) =>
                setRights(checked ? [...rights, right] : rights.filter((other) => other !== right))
              }
            >
              <span className="font-semibold">{rightName[right]}</span>{' '}
              <span className="text-muted">{effects[right]}</span>
            </Check>
          ))}
        </fieldset>
        <TextField
          label="Rights end on"
          hint="Leave it empty when there is no end."
          type="date"
          value={endOn}
          onChange={(event) => setEndOn(event.target.value)}
        />
        <TextField
          label="Address of the contract or permission"
          hint="An https address that only your team can open. Needed with any right."
          type="url"
          pattern="https://.*"
          required={rights.length > 0}
          value={evidence}
          onChange={(event) => setEvidence(event.target.value)}
        />
        <Check checked={confirmed} onChange={setConfirmed}>
          I have read the evidence, and it allows exactly these rights.
        </Check>
        {record.isError && (
          <p role="alert" className="font-semibold text-loss">
            {failureText(record.error)}
          </p>
        )}
        <div className="flex flex-wrap gap-3">
          <Button type="submit" icon={Save} disabled={!confirmed || record.isPending}>
            Save rights
          </Button>
          <Button variant="quiet" onClick={onClose}>
            Cancel
          </Button>
        </div>
      </form>
    </Dialog>
  );
}

function Check({
  checked,
  onChange,
  children,
}: {
  checked: boolean;
  onChange: (checked: boolean) => void;
  children: ReactNode;
}) {
  return (
    <label className="flex min-h-11 items-center gap-3">
      <input
        type="checkbox"
        className="size-5 shrink-0 accent-(--fp-action)"
        checked={checked}
        onChange={(event) => onChange(event.target.checked)}
      />
      <span>{children}</span>
    </label>
  );
}
