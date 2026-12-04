import { HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { map, switchMap } from 'rxjs/operators';
import { CorrectedPageResponse, PageResponse } from '../../basis/basis';
import { InMemorySortKeys, inMemoryLoad } from '../score-table/in-memory-load';
import { TableDef } from '../score-table/table-def';
import { matchesName, rankByName } from './name-search';
import { SpellingCorrectionService } from './spelling-correction';

/** What the search box of a table of rows that the screen has looks in. */
export interface RowSearch<T> {
  /** The names of a row: found and ordered by the rules of a name search, and what a typo is corrected to. */
  names: (row: T) => (string | null | undefined)[];
  /** The other texts of a row, such as its definition: they only have to contain the text of the search. */
  others?: (row: T) => (string | null | undefined)[];
}

/** The rows that a search finds, those with the closest names first. */
export function searchRows<T>(term: string, rows: readonly T[], search: RowSearch<T>): T[] {
  const text = (term ?? '').trim().toLowerCase();
  if (!text) {
    return [...rows];
  }
  const found = rows.filter(row => matchesName(text, ...search.names(row)) ||
    (search.others?.(row) ?? []).some(other => !!other && other.toLowerCase().includes(text)));
  // Found by the term as it is typed: its capitals tell the words of a joined term apart.
  return rankByName(term, found, row => search.names(row).filter(name => !!name).map(name => ({ text: name!, name: name! })));
}

/**
 * Like `inMemoryLoad`, for a table with a search box: the search follows the rules of the lists that the server
 * searches, and a search that finds nothing is made again with its spelling corrected. The view of the table should
 * clear the sort for a search (`searchClearsSort`), so that the closest matches come first.
 */
export function searchedInMemoryLoad<T, const D extends TableDef>(
  table: D, rows: () => readonly T[], sortKeys: InMemorySortKeys<NoInfer<T>, D> | undefined, search: RowSearch<NoInfer<T>>,
  correction: SpellingCorrectionService): (params: HttpParams) => Observable<CorrectedPageResponse<T>> {

  return params => correction.search(
    params.get(table.search!.key) ?? '',
    term => searchRows(term, rows(), search),
    found => found.length === 0,
    () => rows().flatMap(search.names)
  ).pipe(switchMap(({ result, correctedQuery }) => {
    const load = inMemoryLoad as unknown as (def: D, given: () => readonly T[], keys?: InMemorySortKeys<T, D>) =>
      (p: HttpParams) => Observable<PageResponse<T>>;
    return load(table, () => result, sortKeys)(params).pipe(
      map(page => correctedQuery ? { ...page, correctedQuery } : page));
  }));
}
