import { defineTable } from '../../common/score-table';
import { RowSearch } from '../../common/list-search/searched-in-memory-load';

/** The values of a code list, which its edit screen lists. */
export const CODE_LIST_VALUE_TABLE = defineTable({
  storageKey: 'TableColumns-CodeListValuePage',
  columns: [
    { id: 'value', label: 'Value', header: 'Code', width: 0, sortable: true },
    { id: 'meaning', label: 'Meaning', width: '10%', sortable: true },
    { id: 'deprecated', label: 'Deprecated', width: 100, sortable: true },
    { id: 'definition', label: 'Definition', width: '50%', sortable: true },
    { id: 'definitionSource', label: 'Definition Source', width: '15%', sortable: true },
  ],
  search: { key: 'search', placeholder: 'Search' },
});

/** The search of the values looks in their value and meaning as names, and in their definition and its source. */
export const CODE_LIST_VALUE_SEARCH: RowSearch<{
  value?: string; meaning?: string; definition?: { content?: string; source?: string }
}> = {
  names: row => [row.value, row.meaning],
  others: row => [row.definition?.content, row.definition?.source]
};
