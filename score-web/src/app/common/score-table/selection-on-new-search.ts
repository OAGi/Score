import { SelectionModel } from '@angular/cdk/collections';
import { HttpParams } from '@angular/common/http';

/** What changes which page of a search is shown, not what the search finds. */
const PAGE_PARAMS = ['pageIndex', 'pageSize', 'orderBy'];

/**
 * For the `load` of a list with a selection: the selection is cleared when the list is asked for with other filters (a new
 * search, another branch or library), so that no action applies to rows that are not shown. Paging and sorting keep it.
 */
export function selectionClearedOnNewSearch<T>(selection: SelectionModel<T>): (params: HttpParams) => void {
  let shownFilters: string | undefined;
  return params => {
    const filters = PAGE_PARAMS.reduce((rest, name) => rest.delete(name), params).toString();
    if (shownFilters !== undefined && filters !== shownFilters) {
      selection.clear();
    }
    shownFilters = filters;
  };
}
