import { CircleCheck, Pencil, TriangleAlert } from 'lucide-react';
import { useState } from 'react';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { Card, CardHeader } from '@/components/Card';
import { PageContainer } from '@/components/Page';
import { ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { formatDay } from '@/lib/format';
import type { Provider, ProviderSetting } from './admin-data';
import { rightName, settingStateName } from './describe-operations';
import { Facts } from './Facts';
import { RightsDialog } from './RightsDialog';
import { useCanChange } from './use-account';
import { useProviders } from './use-admin';

export function ProvidersPage() {
  const { data: providers, error, refetch } = useProviders();
  const canChange = useCanChange();
  const [editing, setEditing] = useState<Provider | null>(null);
  return (
    <PageContainer
      title="Data sources"
      purpose="What each source allows, and whether its settings are there. Which source is used, and all passwords and keys, are set on the server only. Their values are never shown here."
    >
      {providers ? (
        providers.map((provider) => (
          <ProviderCard
            key={provider.code}
            provider={provider}
            onEdit={canChange && !provider.demo ? () => setEditing(provider) : undefined}
          />
        ))
      ) : (
        <Card>
          {error ? (
            <ErrorState error={error} onRetry={() => void refetch()} />
          ) : (
            <LoadingState label="data sources" rows={8} />
          )}
        </Card>
      )}
      {editing && <RightsDialog provider={editing} onClose={() => setEditing(null)} />}
    </PageContainer>
  );
}

function ProviderCard({ provider, onEdit }: { provider: Provider; onEdit?: () => void }) {
  const { evidenceUrl, reviewer, reviewedOn, rightsEndOn, delayMinutes, settings } = provider;
  return (
    <Card>
      <CardHeader
        title={provider.name}
        description={provider.code}
        aside={
          <div className="flex flex-wrap gap-2">
            {provider.demo && <Badge tone="gold">Invented data</Badge>}
            {provider.inUse && <Badge icon={CircleCheck}>In use</Badge>}
          </div>
        }
      />
      <Facts
        wide
        facts={[
          [
            'Recorded rights',
            provider.rights.length > 0
              ? provider.rights.map((right) => rightName[right]).join(', ')
              : 'None',
          ],
          ['Rights end on', rightsEndOn ? formatDay(rightsEndOn) : 'No end recorded'],
          [
            'Reviewed',
            reviewer && reviewedOn ? `${formatDay(reviewedOn)} by ${reviewer}` : 'Not reviewed',
          ],
          [
            'Evidence',
            evidenceUrl?.startsWith('https://') ? (
              <a
                href={evidenceUrl}
                target="_blank"
                rel="noreferrer"
                className="break-all underline"
              >
                {evidenceUrl}
              </a>
            ) : (
              'None'
            ),
          ],
          ['Declared delay', delayMinutes === null ? null : `${delayMinutes} minutes`],
        ]}
      />
      {settings.length > 0 && <Settings settings={settings} />}
      {onEdit && (
        <Button
          variant="secondary"
          icon={Pencil}
          className="mt-4"
          aria-label={`Change recorded rights: ${provider.name}`}
          onClick={onEdit}
        >
          Change recorded rights
        </Button>
      )}
    </Card>
  );
}

function Settings({ settings }: Pick<Provider, 'settings'>) {
  return (
    <div className="mt-4 border-t border-line pt-3">
      <h3 className="font-semibold">Settings on the server</h3>
      <ul className="mt-2 grid gap-2">
        {settings.map((setting) => (
          <li
            key={setting.variable}
            className="flex flex-wrap items-center justify-between gap-x-4 gap-y-1"
          >
            <span className="min-w-0 break-all">
              {setting.variable}
              {setting.secret && <span className="text-note text-muted"> (secret)</span>}
            </span>
            <StateBadge state={setting.state} />
          </li>
        ))}
      </ul>
    </div>
  );
}

function StateBadge({ state }: Pick<ProviderSetting, 'state'>) {
  const fine = state === 'SET' || state === 'NOT_SET';
  return (
    <Badge
      tone={fine ? 'quiet' : 'warning'}
      icon={state === 'SET' ? CircleCheck : fine ? undefined : TriangleAlert}
    >
      {settingStateName[state]}
    </Badge>
  );
}
