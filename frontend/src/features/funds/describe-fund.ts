import { optionChoices, planChoices } from './explorer-search';
import type { FundPlan } from './fund-data';

export const labelOf = (
  choices: readonly { value: string; label: string }[],
  value: string | null,
) => choices.find((choice) => choice.value === value?.toLowerCase())?.label;

/** Uses the source's words for the option, because "Daily IDCW" and "Monthly IDCW" are different plans. */
export function describePlan({ plan, option, optionText }: FundPlan): string {
  return (
    [labelOf(planChoices, plan), optionText ?? labelOf(optionChoices, option)]
      .filter(Boolean)
      .join(', ') || 'Plan and option not stated'
  );
}

export const fundPath = (schemeCode: string) => `/funds/${encodeURIComponent(schemeCode)}`;

export const holdingsPath = (schemeCode: string) => `${fundPath(schemeCode)}/holdings`;

export const performancePath = (schemeCode: string) => `${fundPath(schemeCode)}/performance`;

export const estimatePath = (schemeCode: string) => `${fundPath(schemeCode)}/estimate`;

export const sectorsPath = (schemeCode: string) => `${fundPath(schemeCode)}/sectors`;

export const accuracyPath = (schemeCode: string) =>
  `/accuracy?scheme=${encodeURIComponent(schemeCode)}`;

export const riskPath = (schemeCode: string) => `${fundPath(schemeCode)}/risk`;
