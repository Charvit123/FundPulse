import type { SelectOption } from '@/components/Field';
import type { FilterChoice } from './fund-data';

/** A code from the address stays selected even when the list does not have it. */
export function toOptions(selected: string, choices: readonly FilterChoice[] = []): SelectOption[] {
  const options = choices.map(({ code, name, group }) => ({
    value: code,
    label: group ? `${group}: ${name}` : name,
  }));
  const isListed = !selected || choices.some(({ code }) => code === selected);
  return isListed ? options : [{ value: selected, label: selected }, ...options];
}
