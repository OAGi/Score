import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { from, Observable, of } from 'rxjs';
import { catchError, concatMap, defaultIfEmpty, filter, switchMap, take } from 'rxjs/operators';
import { isQuoted } from './name-search';

/** The result of a search, and the term that it is of when that is not the requested one. */
export interface CorrectedSearch<T> {
  result: T;
  correctedQuery?: string;
}

/** Corrects the spelling of a search of rows that the browser has, when it finds nothing. */
@Injectable({ providedIn: 'root' })
export class SpellingCorrectionService {
  private readonly http = inject(HttpClient);

  /**
   * Searches with `find`, and when that finds nothing, again with the first suggestion that finds something. The server
   * makes the suggestions, so that a word is corrected by the same rules as in the lists that it searches. A search
   * that cannot be corrected, also because the server does not answer, keeps its own empty result.
   *
   * @param names the names of the rows that are searched
   */
  search<T>(term: string, find: (term: string) => T, isEmpty: (result: T) => boolean,
            names: () => (string | null | undefined)[]): Observable<CorrectedSearch<T>> {
    const requested: CorrectedSearch<T> = { result: find(term) };
    const query = (term ?? '').trim();
    const given = query ? names().filter((name): name is string => !!name) : [];
    if (!isEmpty(requested.result) || !query || isQuoted(query) || given.length === 0) {
      return of(requested);
    }
    return this.http.post<string[]>('/api/core-components/spelling-suggestions', { query, names: given }).pipe(
      switchMap(suggestions => from(suggestions).pipe(
        concatMap(suggestion => of({ result: find(suggestion), correctedQuery: suggestion } as CorrectedSearch<T>)),
        filter(suggested => !isEmpty(suggested.result)),
        take(1),
        defaultIfEmpty(requested))),
      catchError(() => of(requested)));
  }
}
