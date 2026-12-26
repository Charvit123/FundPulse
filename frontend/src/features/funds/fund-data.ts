/** Types and checks for the fund endpoints in docs/API_DOCUMENTATION.md. */
import {
  list,
  object,
  oneOf,
  optionalText,
  parseOrigin,
  parseTotal,
  text,
  type DataOrigin,
} from '@/lib/parse';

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
  /** The scheme's stated benchmark. Null when unknown or not permitted. */
  benchmarkName: string | null;
  /** Null when no source states it. */
  status: SchemeStatus | null;
  /** The plans that fit the search. */
  plans: readonly FundPlan[];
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
  return { funds: list(data).map(parseFund), total: parseTotal(page), ...parseOrigin(meta) };
}

export interface FundDetail extends DataOrigin {
  /** With all its plans. */
  fund: Fund;
}

export function parseFundDetail(body: unknown): FundDetail {
  const { data, meta } = object(body);
  return { fund: parseFund(data), ...parseOrigin(meta) };
}

/** Fund houses and categories both have a code and a name. Only categories have a group. */
export function parseChoices(body: unknown): FilterChoice[] {
  return list(object(body).data).map((item) => {
    const { code, name, group } = object(item);
    return { code: text(code), name: text(name), group: optionalText(group) };
  });
}

function parseFund(item: unknown): Fund {
  const { name, amc, category, benchmark, status, plans } = object(item);
  return {
    name: text(name),
    amcName: text(object(amc).name),
    categoryName: category === null ? null : text(object(category).name),
    benchmarkName: optionalText(benchmark),
    status: oneOf(STATUSES, status),
    plans: list(plans).map(parsePlan),
  };
}

export function parsePlan(item: unknown): FundPlan {
  const { schemeCode, plan, option, optionText } = object(item);
  return {
    schemeCode: text(schemeCode),
    plan: oneOf(PLANS, plan),
    option: oneOf(OPTIONS, option),
    optionText: optionalText(optionText),
  };
}
