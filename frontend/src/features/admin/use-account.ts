import { useOutletContext } from 'react-router';
import type { Account } from './admin-data';

/** True for operators. Viewers see the same pages without the controls. */
export const useCanChange = (): boolean => useOutletContext<Account>().role === 'OPERATOR';
