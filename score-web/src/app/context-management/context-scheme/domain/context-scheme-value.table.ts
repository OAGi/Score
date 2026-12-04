import { defineTable } from '../../../common/score-table';
import { RowSearch } from '../../../common/list-search/searched-in-memory-load';

/** The values of a context scheme, which the create and the edit screen of it list. */
export const CONTEXT_SCHEME_VALUE_TABLE = defineTable({
  storageKey: 'TableColumns-ContextSchemeValuePage',
  columns: [
    { id: 'value', label: 'Value', width: 0, sortable: true },
    { id: 'meaning', label: 'Meaning', width: '50%', sortable: true },
  ],
  search: { key: 'search', placeholder: 'Search' },
});

/** The search of the values looks in their value and meaning, which are their names. */
export const CONTEXT_SCHEME_VALUE_SEARCH: RowSearch<{ value?: string; meaning?: string }> = {
  names: row => [row.value, row.meaning]
};
