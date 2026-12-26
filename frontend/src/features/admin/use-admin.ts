import {
  keepPreviousData,
  queryOptions,
  useMutation,
  useQuery,
  useQueryClient,
  type QueryClient,
} from '@tanstack/react-query';
import { ApiError, apiRequest, type ApiGetOptions } from '@/lib/api-client';
import {
  parseAuditLog,
  parseJobs,
  parseMetrics,
  parseOverview,
  parseProviders,
  parseRejected,
  parseRunAnswer,
  parseRuns,
  parseSession,
  type Account,
  type DayInput,
  type Job,
  type RejectedKind,
  type RunStatus,
  type UsageRight,
} from './admin-data';

type Method = 'GET' | 'POST' | 'PUT' | 'DELETE';
type Path = `/${string}`;

const SESSION = ['admin-session'];
/** Everything that is only for signed-in people. It is removed when a session ends. */
const DATA = 'admin';

/** The server sets this cookie. A page of another site cannot read it, so it cannot send the header. */
function csrfToken(): string {
  return /(?:^|; )XSRF-TOKEN=([^;]*)/.exec(document.cookie)?.[1] ?? '';
}

const adminRequest = <T>(
  method: Method,
  path: Path,
  options: ApiGetOptions<T>,
  body?: unknown,
): Promise<T> =>
  apiRequest(
    `/admin${path}`,
    {
      method,
      credentials: 'same-origin',
      ...(method !== 'GET' && {
        headers: {
          'X-XSRF-TOKEN': csrfToken(),
          ...(body !== undefined && { 'Content-Type': 'application/json' }),
        },
      }),
      ...(body !== undefined && { body: JSON.stringify(body) }),
    },
    options,
  );

/** Changes who is signed in, and forgets what the person before could see. */
function setAccount(client: QueryClient, account: Account | null) {
  client.setQueryData(SESSION, account);
  client.removeQueries({ queryKey: [DATA] });
}

/** Shows the sign-in again when the server says that the session has ended. */
function noticeEndOfSession(client: QueryClient, error: unknown) {
  if (error instanceof ApiError && error.status === 401) setAccount(client, null);
}

function adminQuery<T>(
  path: Path,
  parse: ApiGetOptions<T>['parse'],
  params: Record<string, string | number | undefined> = {},
) {
  return queryOptions({
    queryKey: [DATA, path, params],
    queryFn: async ({ signal, client }) => {
      try {
        return await adminRequest('GET', path, { parse, params, signal });
      } catch (error) {
        noticeEndOfSession(client, error);
        throw error;
      }
    },
  });
}

export const useSession = () =>
  useQuery({
    queryKey: SESSION,
    queryFn: ({ signal }) => adminRequest('GET', '/session', { parse: parseSession, signal }),
    staleTime: 60_000,
  });

export function useSignIn() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (credentials: { username: string; password: string; code: string }) =>
      adminRequest('POST', '/session', { parse: parseSession }, credentials),
    onSuccess: (account) => setAccount(client, account),
    // The password must not stay in the memory of the page.
    gcTime: 0,
  });
}

/** A change by an operator. Everything shown is read again after it, also after a failure. */
function useChange<Input, T>(send: (input: Input) => Promise<T>) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: send,
    onError: (error) => noticeEndOfSession(client, error),
    onSettled: () => client.invalidateQueries({ queryKey: [DATA] }),
  });
}

export function useSignOut() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: () => adminRequest('DELETE', '/session', { parse: parseSession }),
    onSuccess: () => setAccount(client, null),
    onError: (error) => noticeEndOfSession(client, error),
  });
}

export const useOverview = () => useQuery(adminQuery('/overview', parseOverview));
export const useMetrics = () => useQuery(adminQuery('/metrics', parseMetrics));
export const useProviders = () => useQuery(adminQuery('/providers', parseProviders));

const WHILE_RUNNING_MS = 4000;

/** Asks again only while something is running, so that an open page does not keep a session alive. */
const whileRunning = (running: boolean | undefined) => (running ? WHILE_RUNNING_MS : false);

const isRunning = ({ lastRun }: Job) => lastRun?.status === 'RUNNING';

export const useJobs = () =>
  useQuery({
    ...adminQuery('/jobs', parseJobs),
    refetchInterval: ({ state }) => whileRunning(state.data?.some(isRunning)),
  });

export const useRuns = (search: { job?: string; status?: RunStatus; page: number; size: number }) =>
  useQuery({
    ...adminQuery('/runs', parseRuns, { ...search, page: search.page - 1 }),
    placeholderData: keepPreviousData,
    refetchInterval: ({ state }) =>
      whileRunning(state.data?.rows.some(({ status }) => status === 'RUNNING')),
  });

export const useRejectedData = (kind: RejectedKind, page: number, size: number) =>
  useQuery({
    ...adminQuery('/rejected-data', parseRejected, { kind, page: page - 1, size }),
    placeholderData: (previous, query) =>
      (query?.queryKey[2] as { kind?: string } | undefined)?.kind === kind ? previous : undefined,
  });

export const useAuditLog = (page: number, size: number) =>
  useQuery({
    ...adminQuery('/audit-log', parseAuditLog, { page: page - 1, size }),
    placeholderData: keepPreviousData,
  });

export const useStartJob = () =>
  useChange(({ job, days = {} }: { job: string; days?: Partial<Record<DayInput, string>> }) =>
    adminRequest('POST', `/jobs/${job}/runs`, { parse: parseRunAnswer }, days),
  );

export const useSetPause = () =>
  useChange(({ job, reason }: { job: string; reason: string | null }) =>
    adminRequest(
      'PUT',
      `/jobs/${job}/schedule`,
      { parse: parseJobs },
      { paused: reason !== null, reason },
    ),
  );

export const useReadFileAgain = () =>
  useChange((fileId: number) =>
    adminRequest('POST', `/portfolio-files/${fileId}/runs`, { parse: parseRunAnswer }),
  );

export interface RightsInput {
  rights: readonly UsageRight[];
  rightsEndOn: string | null;
  evidenceUrl: string | null;
}

export const useRecordRights = () =>
  useChange(({ code, ...input }: RightsInput & { code: string }) =>
    adminRequest(
      'PUT',
      `/providers/${encodeURIComponent(code)}/rights`,
      { parse: parseProviders },
      input,
    ),
  );
