export interface AppConfig {
  /** Without a trailing slash. */
  apiBaseUrl: string;
  /** Who runs this site and how to reach them. A hosted site always has both, see deploy/compose.yaml. */
  operatorName?: string;
  contactEmail?: string;
}

/** Fails at startup on a wrong setting, rather than later with a confusing network error. */
export function readConfig(env: Partial<ImportMetaEnv>): AppConfig {
  const apiBaseUrl = (env.VITE_API_BASE_URL?.trim() || '/api/v1').replace(/\/+$/, '');
  if (!/^(\/(?!\/)|https?:\/\/)/.test(apiBaseUrl)) {
    throw new Error('VITE_API_BASE_URL must be a path such as /api/v1 or an http(s) URL.');
  }
  return {
    apiBaseUrl,
    operatorName: env.VITE_OPERATOR_NAME?.trim() || undefined,
    contactEmail: env.VITE_CONTACT_EMAIL?.trim() || undefined,
  };
}

export const config = readConfig(import.meta.env);

/** Resolved while building, so the page's code is left out when this is false. */
export const designSystemEnabled =
  import.meta.env.DEV || import.meta.env.VITE_ENABLE_DESIGN_SYSTEM === 'true';
