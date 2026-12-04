import { defineTable } from '../../common/score-table';
import { RowSearch } from '../../common/list-search/searched-in-memory-load';

/** The values of an agency ID list, which its edit screen lists. */
export const AGENCY_ID_LIST_VALUE_TABLE = defineTable({
  storageKey: 'TableColumns-AgencyIdValueListPage',
  columns: [
    { id: 'value', label: 'Value', width: 0, sortable: true },
    { id: 'name', label: 'Meaning', width: '10%', sortable: true },
    { id: 'deprecated', label: 'Deprecated', width: 100, sortable: true },
    { id: 'definition', label: 'Definition', width: '50%', sortable: true },
    { id: 'definitionSource', label: 'Definition Source', width: '15%', sortable: true },
  ],
  search: { key: 'search', placeholder: 'Search' },
});

/** The search of the values looks in their value and name as names, and in their definition. */
export const AGENCY_ID_LIST_VALUE_SEARCH: RowSearch<{ value?: string; name?: string; definition?: { content?: string } }> = {
  names: row => [row.value, row.name],
  others: row => [row.definition?.content]
};
