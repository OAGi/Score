import { HttpClient, HttpParams } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom, of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { defineTable } from '../score-table/table-def';
import { searchedInMemoryLoad } from './searched-in-memory-load';
import { SpellingCorrectionService } from './spelling-correction';

const TABLE = defineTable({
  storageKey: 'TableColumns-SearchedSpecPage',
  columns: [{ id: 'value', label: 'Value', width: 0, sortable: true }],
  search: { key: 'search', placeholder: 'Search' },
});

interface Row {
  value: string;
  definition?: string;
}

describe('searchedInMemoryLoad', () => {
  const rows: Row[] = [{ value: 'Line Item' }, { value: 'Item' }, { value: 'Currency', definition: 'money of a country' }];
  let post: ReturnType<typeof vi.fn>;

  function load(params: Record<string, string>) {
    post = post ?? vi.fn(() => of([]));
    TestBed.configureTestingModule({ providers: [{ provide: HttpClient, useValue: { post } }] });
    const loader = searchedInMemoryLoad(TABLE, (): Row[] => rows, undefined,
      { names: row => [row.value], others: row => [row.definition] }, TestBed.inject(SpellingCorrectionService));
    return firstValueFrom(loader(new HttpParams({ fromObject: params })));
  }

  beforeEach(() => post = undefined as any);

  it('lists the closest names first when no column is chosen, and by the column otherwise', async () => {
    const page = await load({ search: 'Items' });
    expect(page.list.map(r => r.value)).toEqual(['Item', 'Line Item']);
    expect(page.correctedQuery).toBeUndefined();
    TestBed.resetTestingModule();
    const sorted = await load({ search: 'Items', orderBy: '-value' });
    expect(sorted.list.map(r => r.value)).toEqual(['Line Item', 'Item']);
  });

  it('finds a definition that contains the text, without asking for a correction', async () => {
    const page = await load({ search: 'of a country' });
    expect(page.list.map(r => r.value)).toEqual(['Currency']);
    expect(post).not.toHaveBeenCalled();
  });

  it('corrects a search that finds nothing with the first suggestion that finds something', async () => {
    post = vi.fn(() => of(['Nothing', 'Currency']));
    const page = await load({ search: 'Curency' });
    expect(post).toHaveBeenCalledWith('/api/core-components/spelling-suggestions',
      { query: 'Curency', names: ['Line Item', 'Item', 'Currency'] });
    expect(page.list.map(r => r.value)).toEqual(['Currency']);
    expect(page.correctedQuery).toBe('Currency');
  });

  it('keeps the empty result when nothing can be corrected, also when the server fails', async () => {
    post = vi.fn(() => throwError(() => new Error('down')));
    const page = await load({ search: 'Curency' });
    expect(page.list).toEqual([]);
    expect(page.correctedQuery).toBeUndefined();
  });

  it('does not correct a quoted search', async () => {
    post = vi.fn(() => of(['Currency']));
    const page = await load({ search: '"Curency"' });
    expect(page.list).toEqual([]);
    expect(post).not.toHaveBeenCalled();
  });
});
