/** Types and checks for the fund endpoints in docs/API_DOCUMENTATION.md. */

const PLANS = ['DIRECT', 'REGULAR'] as const;
const OPTIONS = ['GROWTH', 'IDCW', 'BONUS'] as const;
const STATUSES = ['ACTIVE', 'MERGED', 'CLOSED'] as const;

export type PlanType = (typeof PLANS)[number];
export type OptionType = (typeof OPTIONS)[number];
export type SchemeStatus = (typeof STATUSES)[number];

export interface FundPlan {
  schemeCode: string;
  /** Null when the source does not say. */
  plan: PlanType | null;
  option: OptionType | null;
  /** The source's own words, such as "Monthly IDCW". */
  optionText: string | null;
}

export interface Fund {
  name: string;
  amcName: string;
  categoryName: string | null;
  /** Null when no source states it. */
  status: SchemeStatus | null;
  /** The plans that fit the search. */
  plans: readonly FundPlan[];
}

/** Where the data comes from. `demo` is true when any of it is invented. */
export interface DataOrigin {
  demo: boolean;
  /** Credits to display. */
  sources: readonly string[];
}

export interface FundList extends DataOrigin {
  funds: readonly Fund[];
  total: number;
}

export interface FilterChoice {
  code: string;
  name: string;
  group: string | null;
}

export function parseFundList(body: unknown): FundList {
  const { data, page, meta } = object(body);
  const total = object(page).totalElements;
  if (typeof total !== 'number') throw new Error('totalElements is missing');
  return { funds: list(data).map(parseFund), total, ...parseOrigin(meta) };
}

/** Fund houses and categories both have a code and a name. Only categories have a group. */
export function parseChoices(body: unknown): FilterChoice[] {
  return list(object(body).data).map((item) => {
    const { code, name, group } = object(item);
    return { code: text(code), name: text(name), group: optionalText(group) };
  });
}

function parseFund(item: unknown): Fund {
  const { name, amc, category, status, plans } = object(item);
  return {
    name: text(name),
    amcName: text(object(amc).name),
    categoryName: category === null ? null : text(object(category).name),
    status: oneOf(STATUSES, status),
    plans: list(plans).map(parsePlan),
  };
}

function parsePlan(item: unknown): FundPlan {
  const { schemeCode, plan, option, optionText } = object(item);
  return {
    schemeCode: text(schemeCode),
    plan: oneOf(PLANS, plan),
    option: oneOf(OPTIONS, option),
    optionText: optionalText(optionText),
  };
}

function parseOrigin(meta: unknown): DataOrigin {
  const { demo, sources } = object(meta);
  if (typeof demo !== 'boolean') throw new Error('demo is missing');
  return {
    demo,
    sources: list(sources).map((source) => {
      const { name, attribution } = object(source);
      return optionalText(attribution) ?? `Source: ${text(name)}`;
    }),
  };
}

function object(value: unknown): Record<string, unknown> {
  if (typeof value !== 'object' || value === null) throw new Error('Expected an object');
  return value as Record<string, unknown>;
}

function list(value: unknown): unknown[] {
  if (!Array.isArray(value)) throw new Error('Expected a list');
  return value as unknown[];
}

function text(value: unknown): string {
  if (typeof value !== 'string') throw new Error('Expected text');
  return value;
}

function optionalText(value: unknown): string | null {
  return value === null || value === undefined ? null : text(value);
}

function oneOf<T extends string>(allowed: readonly T[], value: unknown): T | null {
  if (value === null) return null;
  const known = allowed.find((item) => item === value);
  if (!known) throw new Error(`Expected one of ${allowed.join()}`);
  return known;
}
