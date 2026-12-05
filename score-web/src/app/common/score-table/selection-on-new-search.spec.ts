import { SelectionModel } from '@angular/cdk/collections';
import { HttpParams } from '@angular/common/http';
import { selectionClearedOnNewSearch } from './selection-on-new-search';

describe('selectionClearedOnNewSearch', () => {
  const params = (query: string) => new HttpParams({ fromString: query });

  function create() {
    const selection = new SelectionModel<number>(true, []);
    const loading = selectionClearedOnNewSearch(selection);
    loading(params('pageIndex=0&pageSize=10&releaseIds=1'));
    selection.select(7);
    return { selection, loading };
  }

  it('keeps the selection across paging, sorting and a reload', () => {
    const { selection, loading } = create();

    loading(params('pageIndex=1&pageSize=25&orderBy=%2Bname&releaseIds=1'));
    loading(params('pageIndex=0&pageSize=10&releaseIds=1'));

    expect(selection.selected).toEqual([7]);
  });

  it.each(['releaseIds=2', 'releaseIds=1&name=abc', ''])('clears it when the filters change to "%s"', filters => {
    const { selection, loading } = create();

    loading(params('pageIndex=0&pageSize=10&' + filters));

    expect(selection.selected).toEqual([]);
  });
});
