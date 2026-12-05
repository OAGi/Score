import { ChangeDetectionStrategy, Component, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { HttpParams } from '@angular/common/http';
import { SelectionModel } from '@angular/cdk/collections';
import { of } from 'rxjs';
import { By } from '@angular/platform-browser';
import { Location } from '@angular/common';
import { base64Decode } from '../utility';
import { provideLocationMocks } from '@angular/common/testing';
import { ChangeDetectorRef } from '@angular/core';
import { AccountListService } from '../../account-management/domain/account-list.service';
import { ListPageComponent } from '../list-page/list-page.component';
import { ScoreTableViewComponent } from './score-table-view.component';
import { SCORE_TABLE } from './score-table';
import { MatPaginator } from '@angular/material/paginator';
import { TableColumnsState } from './table-columns-state';
import { defineTable } from './table-def';
import { UserToken } from '../../authentication/domain/auth';

const TABLE = defineTable({
  storageKey: 'TableColumns-ViewSpecPage',
  columns: [
    { id: 'name', label: 'Name', width: 0, sortable: true },
    { id: 'size', label: 'Size', width: 80 },
  ],
  defaultSort: { active: 'name', direction: 'asc' },
  search: { key: 'name', placeholder: 'Search by Name' },
});

const cells = `
  <ng-container scoreColumnDef="name">
    <td score-cell *scoreCellDef="let row"><b class="n">{{ row.name }}</b></td>
  </ng-container>
  <ng-container [scoreColumnDef]="columns.column('size')">
    <th score-header-cell *scoreHeaderCellDef>Custom size</th>
    <td score-cell *scoreCellDef="let row">{{ row.size }}</td>
  </ng-container>`;

abstract class Base {
  columns: TableColumnsState<any> = new TableColumnsState(TABLE, { username: 'view-spec' } as UserToken);
  requests: string[] = [];
  load = (params: HttpParams) => {
    this.requests.push(params.toString());
    return of({ length: 1, list: [{ name: 'a', size: 1 }] } as any);
  };
}

/** No page around at all. */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [...SCORE_TABLE],
  template: `<div class="plain"><score-table-view [table]="columns" [load]="load">${cells}</score-table-view></div>`
})
class PlainHostComponent extends Base {}

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [ListPageComponent, ...SCORE_TABLE],
  template: `<score-list-page title="T"><score-table-view [table]="columns" [load]="load">${cells}</score-table-view></score-list-page>`
})
class ListPageHostComponent extends Base {}

const MULTI_TABLE = defineTable({
  storageKey: 'TableColumns-ViewSpecMultiPage',
  columns: [
    { id: 'name', label: 'Name', width: 0, sortable: true },
    { id: 'size', label: 'Size', width: 80, sortable: true },
  ],
  defaultSort: [{ active: 'name', direction: 'asc' }],
});

const multiCells = `
  <ng-container scoreColumnDef="name"><td score-cell *scoreCellDef="let row">{{ row.name }}</td></ng-container>
  <ng-container scoreColumnDef="size"><td score-cell *scoreCellDef="let row">{{ row.size }}</td></ng-container>`;

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [...SCORE_TABLE],
  template: `<score-table-view [table]="columns" [load]="load" multiSort>${multiCells}</score-table-view>`
})
class MultiSortHostComponent extends Base {
  override columns = new TableColumnsState(MULTI_TABLE, { username: 'view-spec' } as UserToken);
}

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [...SCORE_TABLE],
  template: `<score-table-view [table]="columns" [load]="load" multiSort [multiSortSettings]="false">${multiCells}</score-table-view>`
})
class MultiSortWithoutChipsHostComponent extends Base {
  override columns = new TableColumnsState(MULTI_TABLE, { username: 'view-spec' } as UserToken);
}

const ROWS_TABLE = defineTable({
  storageKey: 'TableColumns-ViewSpecRowsPage',
  columns: [
    { id: 'name', label: 'Name', width: 0 },
    { id: 'size', label: 'Size', width: 80 },
  ],
  fixed: [
    { id: 'icon', position: 'start', width: 40 },
    { id: 'more', position: 'end', header: 'Menu', width: 60 },
  ],
  defaultSort: { active: 'name', direction: 'asc' },
});

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [...SCORE_TABLE],
  template: `
    <score-table-view [table]="columns" [load]="load" [selection]="selection" [rowKey]="rowKey"
      [rowClass]="rowClass" (rowClick)="clicked.push($event.name)" [selectOnRowClick]="selectOnRowClick">
      <ng-container [scoreColumnDef]="columns.column('icon')">
        <td score-cell *scoreCellDef="let row"><i class="icon">i</i></td>
      </ng-container>
      <ng-container scoreColumnDef="name"><td score-cell *scoreCellDef="let row">{{ row.name }}</td></ng-container>
      <ng-container scoreColumnDef="size"><td score-cell *scoreCellDef="let row">{{ row.size }}</td></ng-container>
      <ng-container [scoreColumnDef]="columns.column('more')">
        <td score-cell *scoreCellDef="let row"><button class="more">...</button></td>
      </ng-container>
      @if (withDetail) {
        <ng-container *scoreDetailDef="let row"><p class="detail">Detail of {{ row.name }}</p></ng-container>
      }
    </score-table-view>`
})
class RowsHostComponent extends Base {
  override columns = new TableColumnsState(ROWS_TABLE, { username: 'view-spec' } as UserToken);
  selection = new SelectionModel<string>(true, []);
  rowKey = (row: { name: string }) => row.name;
  rowClass = (row: { name: string }) => row.name === 'a' ? ['first', 'invalid-row'] : null;
  clicked: string[] = [];
  selectOnRowClick = true;
  withDetail = true;
}

/** A screen that says how to draw a row when the table is narrow. */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [...SCORE_TABLE],
  template: `
    <score-table-view [table]="columns" [load]="load" [selection]="selection" [compactBelow]="600" [emptyMessage]="emptyMessage()">
      ${cells}
      <ng-container *scoreCompactDef="let row"><div class="card">Card of {{ row.name }}</div></ng-container>
      <ng-container *scoreDetailDef="let row"><p class="detail">Detail of {{ row.name }}</p></ng-container>
    </score-table-view>`
})
class CompactHostComponent extends Base {
  selection = new SelectionModel<any>(true, []);
  emptyMessage = signal('No data');
}

const COMPACT_FIXED_TABLE = defineTable({
  storageKey: 'TableColumns-ViewSpecCompactFixedPage',
  columns: [{ id: 'name', label: 'Name', width: 0 }],
  fixed: [{ id: 'more', position: 'end', width: 40 }],
});

/** A compact row beside a fixed column. */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [...SCORE_TABLE],
  template: `
    <score-table-view [table]="columns" [load]="load" [selection]="selection" [compactBelow]="600">
      <ng-container scoreColumnDef="name"><td score-cell *scoreCellDef="let row">{{ row.name }}</td></ng-container>
      <ng-container [scoreColumnDef]="columns.column('more')"><td score-cell *scoreCellDef="let row"><button class="more">...</button></td></ng-container>
      <ng-container *scoreCompactDef="let row"><div class="card">Card of {{ row.name }}</div></ng-container>
    </score-table-view>`
})
class CompactFixedHostComponent extends Base {
  override columns = new TableColumnsState(COMPACT_FIXED_TABLE, { username: 'view-spec' } as UserToken);
  selection = new SelectionModel<any>(true, []);
}

/** A compact row that has the controls of the fixed column. */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [...SCORE_TABLE],
  template: `
    <score-table-view [table]="columns" [load]="load" [compactBelow]="600">
      <ng-container scoreColumnDef="name"><td score-cell *scoreCellDef="let row">{{ row.name }}</td></ng-container>
      <ng-container [scoreColumnDef]="columns.column('more')"><td score-cell *scoreCellDef="let row"><button class="more">...</button></td></ng-container>
      <ng-container *scoreCompactDef="let row; hide: ['more']"><div class="card">Card of {{ row.name }} <button class="more-in-card">...</button></div></ng-container>
    </score-table-view>`
})
class CompactHiddenFixedHostComponent extends Base {
  override columns = new TableColumnsState(COMPACT_FIXED_TABLE, { username: 'view-spec' } as UserToken);
}

/** A cell with control flow in it: the query for the header cell of its column then runs again with every row. */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [...SCORE_TABLE],
  template: `
    <score-table-view [table]="columns" [load]="load">
      <ng-container scoreColumnDef="name">
        <td score-cell *scoreCellDef="let row">
          @if (row.codeListId) {
            <div><a target="_blank" href="/code_list/{{ row.codeListId }}"><span>{{ row.name }}</span></a></div>
          }
          @if (!row.codeListId) {
            <div><span>{{ row.name }}</span></div>
          }
        </td>
      </ng-container>
      <ng-container scoreColumnDef="size"><td score-cell *scoreCellDef="let row">{{ row.size }}</td></ng-container>
    </score-table-view>`
})
class ControlFlowCellHostComponent extends Base {}

const DIALOG_TABLE = defineTable({
  storageKey: 'TableColumns-ViewSpecDialogPage',
  columns: [
    { id: 'name', label: 'Name', width: 0, sortable: true },
    { id: 'size', label: 'Size', width: 80 },
  ],
  defaultSort: { active: 'name', direction: 'asc' },
  search: { key: 'name', placeholder: 'Search by Name' },
  filters: [
    { type: 'updater', key: 'ownerLoginIdList', label: 'Owner' },
    { type: 'updater', key: 'updaterLoginIdList', label: 'Updater' },
  ],
});

/** What a dialog needs: no URL, parameters of its own that arrive late, one choice, and its own things around the search box. */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [...SCORE_TABLE],
  template: `
    <score-table-view [table]="columns" [load]="load" [selection]="selection" singleSelect
      [syncUrl]="false" [extraParams]="extra()" [ready]="ready()" advancedSearchOffset="11.5rem">
      <div searchPrefix class="prefix">Branch</div>
      <div advancedFilters class="state">State</div>
      <ng-container scoreColumnDef="name"><td score-cell *scoreCellDef="let row">{{ row.name }}</td></ng-container>
      <ng-container scoreColumnDef="size"><td score-cell *scoreCellDef="let row">{{ row.size }}</td></ng-container>
    </score-table-view>`
})
class DialogHostComponent extends Base {
  override columns = new TableColumnsState(DIALOG_TABLE, { username: 'view-spec' } as UserToken);
  selection = new SelectionModel<{ name: string }>(true, []);
  ready = signal(false);
  extra = signal<Record<string, string | null>>({ libraryId: '1', releaseId: '7', states: 'Published,Production', skipped: null });
  override load = (params: HttpParams) => {
    this.requests.push(params.toString());
    return of({ length: 2, list: [{ name: 'a', size: 1 }, { name: 'b', size: 2 }] } as any);
  };
}

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [...SCORE_TABLE],
  template: `<score-table-view [table]="columns" [load]="load" searchClearsSort>${cells}</score-table-view>`
})
class SearchClearsSortHostComponent extends Base {}

const MULTI_SEARCH_TABLE = defineTable({
  ...MULTI_TABLE,
  storageKey: 'TableColumns-ViewSpecMultiSearchPage',
  search: { key: 'name', placeholder: 'Search by Name' },
});

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [...SCORE_TABLE],
  template: `<score-table-view [table]="columns" [load]="load" multiSort searchClearsSort>${multiCells}</score-table-view>`
})
class MultiSortSearchClearsSortHostComponent extends Base {
  override columns = new TableColumnsState(MULTI_SEARCH_TABLE, { username: 'view-spec' } as UserToken);
}

/** An endpoint that corrects the spelling of one search term. */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [...SCORE_TABLE],
  template: `<score-table-view [table]="columns" [load]="load">${cells}</score-table-view>`
})
class CorrectingHostComponent extends Base {
  override load = (params: HttpParams) => {
    this.requests.push(params.toString());
    const correctedQuery = params.get('name') === 'idnetifier' ? 'Identifier'
      : params.get('name') === 'bil of materal' && params.get('expandTerms') !== 'false' ? 'Bill of Material' : undefined;
    const alsoSearchedAs = params.get('expandTerms') === 'false' ? undefined
      : params.get('name') === 'bil of materal' ? [{ query: 'BOM', type: 'ABBREVIATION' }]
      : params.get('name') === 'bill of material' ? [{ query: 'BOM', type: 'ABBREVIATION' }]
      : params.get('name') === 'wgs84' ? [{ query: 'WGS 84', type: 'ALIAS' }, { query: 'WGS', type: 'ALIAS' }, { query: 'EPSG:4326', type: 'ALIAS' }]
      : params.get('name') === 'epsg' ? [{ query: 'European Petroleum Survey Group', type: 'FULL_FORM' }, { query: 'WGS84', type: 'ALIAS' },
        { query: 'WGS 84', type: 'ALIAS' }, { query: 'Well Known Text', type: 'RELATED' }, { query: 'Geometry', type: 'RELATED' }]
      : undefined;
    return of({ length: 1, list: [{ name: 'a', size: 1 }], correctedQuery, alsoSearchedAs } as any);
  };
}

/** The paginator is private to the view, which the tests read to see what the view sets on it. */
function paginatorOf(view: ScoreTableViewComponent): MatPaginator {
  return (view as unknown as { paginator(): MatPaginator }).paginator();
}

describe('ScoreTableViewComponent', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      imports: [NoopAnimationsModule],
      providers: [provideRouter([]), provideLocationMocks(), provideHttpClient(), provideHttpClientTesting()]
    });
  });

  it('works without any page around it: search, table with cells, paginator', () => {
    const fixture = TestBed.createComponent(PlainHostComponent);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;

    expect(el.querySelector('.plain score-search-bar')).toBeTruthy();
    expect(el.querySelector('.plain score-column-selector')).toBeTruthy();
    expect(el.querySelector('.plain score-paginator')).toBeTruthy();
    expect(Array.from(el.querySelectorAll('th')).map(t => t.textContent.trim())).toEqual(['Name', 'Custom size']);
    expect(el.querySelector('td b.n').textContent).toBe('a');
    expect(fixture.componentInstance.requests).toEqual(['pageIndex=0&pageSize=10&orderBy=%2Bname']);
  });

  it('loads the last page that is left when the page it asks for is gone', () => {
    const fixture = TestBed.createComponent(PlainHostComponent);
    let length = 12;
    fixture.componentInstance.load = (params: HttpParams) => {
      fixture.componentInstance.requests.push(params.toString());
      const list = Number(params.get('pageIndex')) * 10 < length ? [{ name: 'a', size: 1 }] : [];
      return of({ length, list } as any);
    };
    fixture.detectChanges();
    const view = fixture.debugElement.query(By.directive(ScoreTableViewComponent)).componentInstance as ScoreTableViewComponent;
    paginatorOf(view).pageIndex = 1;
    view.reload();
    fixture.componentInstance.requests.length = 0;

    length = 10;
    view.reload();

    expect(fixture.componentInstance.requests.map(r => new HttpParams({ fromString: r }).get('pageIndex'))).toEqual(['1', '0']);
    expect(paginatorOf(view).pageIndex).toBe(0);
    expect(paginatorOf(view).length).toBe(10);
    expect(view.dataSource.data.length).toBe(1);

    paginatorOf(view).pageIndex = 1;
    length = 0;
    view.reload();

    expect(paginatorOf(view).pageIndex).toBe(0);
    expect(view.dataSource.data).toEqual([]);
  });

  it('is shown by score-list-page in place of its own table region', () => {
    const fixture = TestBed.createComponent(ListPageHostComponent);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;

    expect(el.querySelectorAll('.table-container').length).toBe(1);
    expect(el.querySelector('mat-card > score-table-view')).toBeTruthy();
    expect(el.querySelector('mat-toolbar span.title').textContent).toBe('T');
  });

  it('refuses a column without a column definition', () => {
    @Component({
      changeDetection: ChangeDetectionStrategy.Eager,
      imports: [...SCORE_TABLE],
      template: `<score-table-view [table]="columns" [load]="load">
        <ng-container scoreColumnDef="name">
          <td score-cell *scoreCellDef="let row">{{ row.name }}</td>
        </ng-container></score-table-view>`
    })
    class IncompleteHostComponent extends Base {}

    const fixture = TestBed.createComponent(IncompleteHostComponent);
    expect(() => fixture.detectChanges()).toThrowError(/missing scoreColumnDef for \[size\]/);
  });

  describe('multiSort', () => {
    const headerOf = (el: HTMLElement, text: string) =>
      Array.from(el.querySelectorAll('th')).find(t => t.textContent.trim().startsWith(text)) as HTMLElement;
    const chips = (el: HTMLElement) => Array.from(el.querySelectorAll('mat-chip-row')).map(c => c.textContent.trim().replace(/\s+/g, ' '));

    it('sorts by several columns, in the order of the clicks, with the sort chips', () => {
      const fixture = TestBed.createComponent(MultiSortHostComponent);
      fixture.detectChanges();
      const el: HTMLElement = fixture.nativeElement;
      const requests = fixture.componentInstance.requests;

      expect(requests).toEqual(['pageIndex=0&pageSize=10&orderBy=%2Bname']);
      expect(el.querySelector('table[matMultiSort], table.mat-mdc-table')).toBeTruthy();
      expect(chips(el).length).toBe(1);

      headerOf(el, 'Size').click();
      fixture.detectChanges();
      expect(requests.at(-1)).toBe('pageIndex=0&pageSize=10&orderBy=%2Bname,%2Bsize');
      expect(chips(el).length).toBe(2);

      headerOf(el, 'Size').click();
      fixture.detectChanges();
      expect(requests.at(-1)).toBe('pageIndex=0&pageSize=10&orderBy=%2Bname,-size');

      headerOf(el, 'Size').click();
      fixture.detectChanges();
      expect(requests.at(-1)).toBe('pageIndex=0&pageSize=10&orderBy=%2Bname');
    });

    it('can leave out the sort chips', () => {
      const fixture = TestBed.createComponent(MultiSortWithoutChipsHostComponent);
      fixture.detectChanges();
      expect(fixture.nativeElement.querySelector('mat-multi-sort-table-settings')).toBeNull();
      expect(fixture.nativeElement.querySelector('score-column-selector')).toBeTruthy();
    });

    it('does not show the chips for a table that sorts by one column', () => {
      const fixture = TestBed.createComponent(PlainHostComponent);
      fixture.detectChanges();
      expect(fixture.nativeElement.querySelector('mat-multi-sort-table-settings')).toBeNull();
    });
  });

  describe('compact row', () => {
    let notify: () => void;
    let width: number;

    beforeEach(() => {
      width = 1000;
      vi.stubGlobal('ResizeObserver', class {
        constructor(callback: () => void) {
          notify = callback;
        }
        observe() {
        }
        disconnect() {
        }
      });
      vi.spyOn(HTMLElement.prototype, 'clientWidth', 'get').mockImplementation(() => width);
    });

    afterEach(() => {
      vi.unstubAllGlobals();
      vi.restoreAllMocks();
    });

    const resizeTo = (fixture: ComponentFixture<unknown>, px: number) => {
      width = px;
      notify();
      fixture.detectChanges();
    };

    it('draws the columns while the table is wide, and the screen\'s row (beside the checkbox) when it is narrow', () => {
      const fixture = TestBed.createComponent(CompactHostComponent);
      fixture.detectChanges();
      const el: HTMLElement = fixture.nativeElement;
      resizeTo(fixture, 1000);
      expect(el.querySelector('.card')).toBeNull();
      expect(el.querySelector('score-column-selector')).toBeTruthy();
      expect(el.querySelector('tr.detail-row')).toBeTruthy();
      expect(Array.from(el.querySelectorAll('th')).map(t => t.textContent.trim())).toEqual(['', 'Name', 'Custom size']);

      resizeTo(fixture, 600);
      expect(el.querySelector('table.compact')).toBeTruthy();
      // The row is the screen's: choosing columns would change nothing.
      expect(el.querySelector('score-column-selector')).toBeNull();
      // Nothing opens under the compact row, which already shows what there is.
      expect(el.querySelector('tr.detail-row')).toBeNull();
      expect(el.querySelector('table.has-detail')).toBeNull();
      expect(el.querySelector('td.compact-cell .card').textContent).toBe('Card of a');
      expect(Array.from(el.querySelector('tr.element-row').children).map(td => td.classList.contains('mat-column-select') || td.classList.contains('compact-cell')))
        .toEqual([true, true]);

      resizeTo(fixture, 601);
      expect(el.querySelector('.card')).toBeNull();
    });

    it('says that there is no data when the compact layout has no rows, and only then (the columns have their headers)', () => {
      const fixture = TestBed.createComponent(CompactHostComponent);
      fixture.componentInstance.load = () => of({ length: 0, list: [] } as any);
      fixture.detectChanges();
      const el: HTMLElement = fixture.nativeElement;
      const message = () => el.querySelector('.no-data') as HTMLElement;
      resizeTo(fixture, 1000);
      expect(message()).toBeNull();
      resizeTo(fixture, 500);
      expect(message().textContent.trim()).toBe('No data');
      // What the screen says instead.
      fixture.componentInstance.emptyMessage.set('No Thing');
      fixture.detectChanges();
      expect(message().textContent.trim()).toBe('No Thing');
      // It is not a row of the table.
      expect(el.querySelectorAll('tbody tr').length).toBe(0);
      resizeTo(fixture, 1000);
      expect(message()).toBeNull();
    });

    it('keeps the fixed columns (a row menu) beside the compact row', () => {
      const fixture = TestBed.createComponent(CompactFixedHostComponent);
      fixture.detectChanges();
      resizeTo(fixture, 500);
      const row = fixture.nativeElement.querySelector('tr.element-row') as HTMLElement;
      expect(Array.from(row.children).map(td => td.className.match(/mat-column-(\w+)/)[1])).toEqual(['select', 'compact', 'more']);
      expect(row.querySelector('.card')).toBeTruthy();
      expect(row.querySelector('button.more')).toBeTruthy();
    });

    it('leaves out the fixed columns that the compact row has taken over', () => {
      const fixture = TestBed.createComponent(CompactHiddenFixedHostComponent);
      fixture.detectChanges();
      resizeTo(fixture, 1000);
      const columns = () => Array.from(fixture.nativeElement.querySelector('tr.element-row').children)
        .map((td: Element) => td.className.match(/mat-column-(\w+)/)[1]);
      expect(columns()).toEqual(['name', 'more']);
      resizeTo(fixture, 500);
      expect(columns()).toEqual(['compact']);
    });

    it('keeps the columns at any width without *scoreCompactDef', () => {
      const fixture = TestBed.createComponent(PlainHostComponent);
      fixture.detectChanges();
      resizeTo(fixture, 100);
      expect(fixture.nativeElement.querySelector('table.compact')).toBeNull();
      expect(fixture.nativeElement.querySelectorAll('th').length).toBe(2);
    });
  });

  describe('fixed columns, detail row and row hooks', () => {
    const render = () => {
      const fixture = TestBed.createComponent(RowsHostComponent);
      fixture.detectChanges();
      return fixture;
    };
    const dataRow = (el: HTMLElement) => el.querySelector('tr.element-row') as HTMLElement;

    it('shows the fixed columns before and after the selectable ones, but not in the column selector', () => {
      const fixture = render();
      const el: HTMLElement = fixture.nativeElement;
      expect(Array.from(el.querySelectorAll('th')).map(t => t.textContent.trim())).toEqual(['', '', 'Name', 'Size', 'Menu']);
      expect(Array.from(dataRow(el).querySelectorAll('td')).map(t => t.classList.contains('mat-column-icon') || t.classList.contains('mat-column-more'))
      ).toEqual([false, true, false, false, true]);
      expect(fixture.componentInstance.columns.list().map(c => c.name)).toEqual(['Name', 'Size']);
      expect(el.querySelector('th.mat-column-more .resize-handle')?.getAttribute('style')).toContain('display: none');
    });

    it('opens the detail row under a clicked row, and closes it on the next click', () => {
      const fixture = render();
      const el: HTMLElement = fixture.nativeElement;
      const detailTd = () => el.querySelector('tr.detail-row td') as HTMLElement;

      expect(el.querySelectorAll('tr.detail-row').length).toBe(1);
      expect(detailTd().getAttribute('colspan')).toBe('5');
      expect(el.querySelector('table.has-detail')).toBeTruthy();
      expect(el.querySelector('.expanded-row')).toBeNull();

      dataRow(el).click();
      fixture.detectChanges();
      expect(el.querySelector('tr.element-row.expanded-row')).toBeTruthy();
      expect(detailTd().textContent).toContain('Detail of a');

      dataRow(el).click();
      fixture.detectChanges();
      expect(el.querySelector('.expanded-row')).toBeNull();
    });

    it('has no detail row, and no room for one, without *scoreDetailDef', () => {
      const fixture = TestBed.createComponent(RowsHostComponent);
      fixture.componentInstance.withDetail = false;
      fixture.detectChanges();
      expect(fixture.nativeElement.querySelector('tr.detail-row')).toBeNull();
      expect(fixture.nativeElement.querySelector('table.has-detail')).toBeNull();
    });

    it('gives a row its class, tells about a click and selects on it', () => {
      const fixture = render();
      const host = fixture.componentInstance;
      const row = dataRow(fixture.nativeElement);
      expect(row.classList.contains('first') && row.classList.contains('invalid-row')).toBe(true);

      row.click();
      fixture.detectChanges();
      expect(host.clicked).toEqual(['a']);
      expect(host.selection.selected).toEqual(['a']);

      row.click();
      expect(host.selection.selected).toEqual([]);
    });

    it('does not select on a click when it is told not to', () => {
      const fixture = TestBed.createComponent(RowsHostComponent);
      fixture.componentInstance.selectOnRowClick = false;
      fixture.detectChanges();
      dataRow(fixture.nativeElement).click();
      expect(fixture.componentInstance.clicked).toEqual(['a']);
      expect(fixture.componentInstance.selection.selected).toEqual([]);
    });

    it('judges the header checkbox by the shown rows only, and keeps the selection of other pages', () => {
      const fixture = TestBed.createComponent(RowsHostComponent);
      const host = fixture.componentInstance;
      host.selection.select('other-page');
      fixture.detectChanges();
      const view = fixture.debugElement.query(By.directive(ScoreTableViewComponent)).componentInstance as ScoreTableViewComponent;
      expect(view.isAllSelected()).toBe(false);
      expect(view.isSomeSelected()).toBe(false);

      view.masterToggle();
      expect(host.selection.selected.sort()).toEqual(['a', 'other-page']);
      expect(view.isAllSelected()).toBe(true);

      view.masterToggle();
      expect(host.selection.selected).toEqual(['other-page']);
    });
  });

  it('keeps the default header of a column whose cell has control flow, when the columns change', () => {
    const fixture = TestBed.createComponent(ControlFlowCellHostComponent);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    const headers = () => Array.from(el.querySelectorAll('th')).map(t => t.textContent.trim());
    expect(headers()).toEqual(['Name', 'Size']);

    const columns = fixture.componentInstance.columns;
    columns.update([{ name: 'Size', selected: true }, { name: 'Name', selected: true }]);
    fixture.detectChanges();
    expect(headers()).toEqual(['Size', 'Name']);

    columns.update([{ name: 'Size', selected: true }, { name: 'Name', selected: false }]);
    fixture.detectChanges();
    expect(headers()).toEqual(['Size']);
  });

  describe('in a dialog', () => {
    beforeEach(() => {
      TestBed.overrideProvider(AccountListService, { useValue: { getAccountNames: () => of(['x', 'y']) } });
      TestBed.configureTestingModule({ providers: [{ provide: AccountListService, useValue: { getAccountNames: () => of(['x', 'y']) } }] });
    });
    const render = () => {
      const fixture = TestBed.createComponent(DialogHostComponent);
      fixture.detectChanges();
      return fixture;
    };
    const openAdvancedSearch = (fixture: any) => {
      (fixture.nativeElement.querySelector('.main-search button:last-of-type') as HTMLElement).click();
      fixture.detectChanges();
    };
    const viewOf = (fixture: any) => fixture.debugElement.query(By.directive(ScoreTableViewComponent)).componentInstance as ScoreTableViewComponent;

    it('waits until the screen is ready, then loads with the screen\'s parameters and leaves a null one out', () => {
      const fixture = render();
      const host = fixture.componentInstance;
      expect(host.requests).toEqual([]);

      host.ready.set(true);
      fixture.detectChanges();
      expect(host.requests).toEqual(['pageIndex=0&pageSize=10&orderBy=%2Bname&libraryId=1&releaseId=7&states=Published,Production']);
    });

    it('searches again from the first page when the screen\'s parameters change', () => {
      const fixture = render();
      const host = fixture.componentInstance;
      host.ready.set(true);
      fixture.detectChanges();

      host.extra.set({ libraryId: '1', releaseId: '9', states: 'Published' });
      fixture.detectChanges();
      expect(host.requests).toHaveLength(2);
      expect(host.requests.at(-1)).toBe('pageIndex=0&pageSize=10&orderBy=%2Bname&libraryId=1&releaseId=9&states=Published');
    });

    it('does not read or write the URL', () => {
      const location = TestBed.inject(Location);
      const replaceState = vi.spyOn(location, 'replaceState');
      const fixture = render();
      fixture.componentInstance.ready.set(true);
      fixture.detectChanges();
      viewOf(fixture).onSearch();
      expect(replaceState).not.toHaveBeenCalled();
    });

    it('selects one row at a time, with no select-all checkbox', () => {
      const fixture = render();
      fixture.componentInstance.ready.set(true);
      fixture.detectChanges();
      const el: HTMLElement = fixture.nativeElement;
      const rows = el.querySelectorAll<HTMLElement>('tr.element-row');
      const host = fixture.componentInstance;

      expect(el.querySelector('th mat-checkbox')).toBeNull();
      rows[0].click();
      fixture.detectChanges();
      expect(host.selection.selected.map(r => r.name)).toEqual(['a']);
      rows[1].click();
      fixture.detectChanges();
      expect(host.selection.selected.map(r => r.name)).toEqual(['b']);
      rows[1].click();
      fixture.detectChanges();
      expect(host.selection.selected).toEqual([]);
    });

    it('shows what the screen puts before the search box and among the advanced filters', () => {
      const fixture = render();
      fixture.componentInstance.ready.set(true);
      fixture.detectChanges();
      const el: HTMLElement = fixture.nativeElement;
      expect(el.querySelector('.main-search .prefix')).toBeTruthy();

      openAdvancedSearch(fixture);
      const advanced = el.querySelector<HTMLElement>('.advanced-search > div');
      expect(advanced.style.paddingLeft).toBe('11.5rem');
      expect(advanced.querySelector('.row > .state')).toBeTruthy();
    });

    it('has a choice list for each updater filter, and sends each one under its own name', () => {
      const fixture = render();
      const host = fixture.componentInstance;
      host.ready.set(true);
      fixture.detectChanges();
      const view = viewOf(fixture);
      openAdvancedSearch(fixture);

      expect(Object.keys(view.updaterFilters)).toEqual(['ownerLoginIdList', 'updaterLoginIdList']);
      expect(fixture.nativeElement.querySelectorAll('.advanced-search mat-select').length).toBe(2);

      view.query.values['ownerLoginIdList'] = ['x'];
      view.query.values['updaterLoginIdList'] = ['y'];
      view.onSearch();
      expect(host.requests.at(-1)).toContain('ownerLoginIdList=x&updaterLoginIdList=y');
    });
  });

  describe('searchClearsSort', () => {
    function open() {
      const fixture = TestBed.createComponent(SearchClearsSortHostComponent);
      fixture.detectChanges();
      const el: HTMLElement = fixture.nativeElement;
      const input = el.querySelector('score-search-bar input') as HTMLInputElement;
      return {
        sortOfHeader: () => el.querySelector('th').getAttribute('aria-sort'),
        header: () => el.querySelector('th') as HTMLElement,
        async type(text: string) {
          await fixture.whenStable();
          input.value = text;
          input.dispatchEvent(new Event('input'));
          fixture.detectChanges();
        },
        search() {
          input.dispatchEvent(new KeyboardEvent('keyup', { key: 'Enter' }));
          fixture.detectChanges();
          const requests = fixture.componentInstance.requests;
          return new HttpParams({ fromString: requests[requests.length - 1] });
        }
      };
    }

    it('leaves the table unsorted for a text, and brings the default sort back when the text is erased', async () => {
      const page = open();
      expect(page.sortOfHeader()).toBe('ascending');

      await page.type('a');
      expect(page.search().get('orderBy')).toBeNull();
      expect(page.sortOfHeader()).toBe('none');

      await page.type('');
      expect(page.search().get('orderBy')).toBe('+name');
      expect(page.sortOfHeader()).toBe('ascending');
    });

    it('clears every sort of a multiSort table for a text, with its chips, and brings the default sorts back', async () => {
      const fixture = TestBed.createComponent(MultiSortSearchClearsSortHostComponent);
      fixture.detectChanges();
      const el: HTMLElement = fixture.nativeElement;
      const input = el.querySelector('score-search-bar input') as HTMLInputElement;
      const requests = fixture.componentInstance.requests;
      const chips = () => el.querySelectorAll('mat-chip-row').length;
      const type = async (text: string) => {
        await fixture.whenStable();
        input.value = text;
        input.dispatchEvent(new Event('input'));
        fixture.detectChanges();
      };
      const search = () => {
        input.dispatchEvent(new KeyboardEvent('keyup', { key: 'Enter' }));
        fixture.detectChanges();
        return new HttpParams({ fromString: requests[requests.length - 1] });
      };
      await fixture.whenStable();
      const count = requests.length;

      await type('a');
      expect(requests.length).toBe(count);
      expect(chips()).toBe(0);
      expect(search().get('orderBy')).toBeNull();

      await type('');
      expect(chips()).toBe(1);
      expect(search().get('orderBy')).toBe('+name');
    });

    it('keeps a column that was chosen after the search when the text is erased', async () => {
      const page = open();
      await page.type('a');
      page.search();
      page.header().click();

      const chosen = page.search().get('orderBy');
      await page.type('');
      expect(chosen).not.toBeNull();
      expect(page.search().get('orderBy')).toBe(chosen);
    });
  });

  it('tells that the list is of a corrected search term, until a search that needed no correction', async () => {
    const fixture = TestBed.createComponent(CorrectingHostComponent);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    const input = el.querySelector('score-search-bar input') as HTMLInputElement;
    const search = async (text: string) => {
      await fixture.whenStable();
      input.value = text;
      input.dispatchEvent(new Event('input'));
      input.dispatchEvent(new KeyboardEvent('keyup', { key: 'Enter' }));
      fixture.detectChanges();
    };
    const notice = () => el.querySelector('.corrected-query')?.textContent.trim().replace(/\s+/g, ' ') ?? null;
    expect(notice()).toBeNull();

    await search('idnetifier');
    expect(notice()).toBe('No results for “idnetifier”. Showing results for “Identifier”.');

    await search('Identifier');
    expect(notice()).toBeNull();
  });

  it('tells that an abbreviation was searched as well, and searches only the term as written on request', async () => {
    const fixture = TestBed.createComponent(CorrectingHostComponent);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    const input = el.querySelector('score-search-bar input') as HTMLInputElement;
    const notice = () => el.querySelector('.also-searched')?.textContent.trim().replace(/\s+/g, ' ') ?? null;
    await fixture.whenStable();
    input.value = 'bill of material';
    input.dispatchEvent(new Event('input'));
    input.dispatchEvent(new KeyboardEvent('keyup', { key: 'Enter' }));
    fixture.detectChanges();
    expect(notice()).toBe('Including results for “BOM”. Search only for “bill of material”');

    (el.querySelector('.also-searched button.search-only') as HTMLButtonElement).click();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(notice()).toBeNull();
    expect(fixture.componentInstance.requests.at(-1)).toContain('expandTerms=false');
  });

  it('searches the corrected term as it is written when "Search only for" names it', async () => {
    const fixture = TestBed.createComponent(CorrectingHostComponent);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    const input = el.querySelector('score-search-bar input') as HTMLInputElement;
    const notice = () => el.querySelector('.also-searched')?.textContent.trim().replace(/\s+/g, ' ') ?? null;
    await fixture.whenStable();
    input.value = 'bil of materal';
    input.dispatchEvent(new Event('input'));
    input.dispatchEvent(new KeyboardEvent('keyup', { key: 'Enter' }));
    fixture.detectChanges();
    expect(notice()).toBe('Including results for “BOM”. Search only for “Bill of Material”');

    (el.querySelector('.also-searched button.search-only') as HTMLButtonElement).click();
    await fixture.whenStable();
    fixture.detectChanges();
    const request = new URLSearchParams(fixture.componentInstance.requests.at(-1));
    expect(request.get('name')).toBe('Bill of Material');
    expect(request.get('expandTerms')).toBe('false');
    expect(input.value).toBe('Bill of Material');
    expect(notice()).toBeNull();
  });

  it('names the terms that were searched as well only when asked', async () => {
    const fixture = TestBed.createComponent(CorrectingHostComponent);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    const input = el.querySelector('score-search-bar input') as HTMLInputElement;
    const notice = () => el.querySelector('.also-searched')?.textContent.trim().replace(/\s+/g, ' ') ?? null;
    await fixture.whenStable();
    input.value = 'epsg';
    input.dispatchEvent(new Event('input'));
    input.dispatchEvent(new KeyboardEvent('keyup', { key: 'Enter' }));
    fixture.detectChanges();
    expect(notice()).toBe('Including results for “European Petroleum Survey Group” and 4 more. Search only for “epsg”');

    (el.querySelector('.also-searched button[aria-expanded="false"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(notice()).toBe('Including results with related terms (hide). Search only for “epsg” Full form: “European Petroleum Survey Group”Same meaning: “WGS84”, “WGS 84”Related components: “Well Known Text”, “Geometry”');
    expect(Array.from(el.querySelectorAll('.related-terms li')).map(li => li.textContent.trim())).toEqual([
      'Full form: “European Petroleum Survey Group”', 'Same meaning: “WGS84”, “WGS 84”', 'Related components: “Well Known Text”, “Geometry”']);

    (el.querySelector('.also-searched button[aria-expanded="true"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(notice()).toBe('Including results for “European Petroleum Survey Group” and 4 more. Search only for “epsg”');
  });

  it('names the first term and counts the others', async () => {
    const fixture = TestBed.createComponent(CorrectingHostComponent);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    const input = el.querySelector('score-search-bar input') as HTMLInputElement;
    const notice = () => el.querySelector('.also-searched')?.textContent.trim().replace(/\s+/g, ' ') ?? null;
    await fixture.whenStable();
    input.value = 'wgs84';
    input.dispatchEvent(new Event('input'));
    input.dispatchEvent(new KeyboardEvent('keyup', { key: 'Enter' }));
    fixture.detectChanges();
    expect(notice()).toBe('Including results for “WGS 84” and 2 more. Search only for “wgs84”');

    (el.querySelector('.also-searched button[aria-expanded="false"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(notice()).toContain('(hide)');
    expect(el.querySelector('.related-terms li')?.textContent.trim()).toBe('Same meaning: “WGS 84”, “WGS”, “EPSG:4326”');
  });

  it('goes back to the list with the abbreviation after searching only the term as written', async () => {
    const fixture = TestBed.createComponent(CorrectingHostComponent);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    const location = TestBed.inject(Location);
    const go = vi.spyOn(location, 'go');
    const input = el.querySelector('score-search-bar input') as HTMLInputElement;
    const notice = () => el.querySelector('.also-searched')?.textContent.trim().replace(/\s+/g, ' ') ?? null;
    await fixture.whenStable();
    input.value = 'bill of material';
    input.dispatchEvent(new Event('input'));
    input.dispatchEvent(new KeyboardEvent('keyup', { key: 'Enter' }));
    fixture.detectChanges();
    expect(notice()).not.toBeNull();
    // A search replaces the entry of the history; only the choice of the term as written adds one.
    expect(go).not.toHaveBeenCalled();

    (el.querySelector('.also-searched button.search-only') as HTMLButtonElement).click();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(notice()).toBeNull();
    expect(go).toHaveBeenCalledTimes(1);
    expect(base64Decode(new URLSearchParams(go.mock.calls[0][1]).get('q'))).toContain('expandTerms=false');

    location.back();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(notice()).not.toBeNull();
    expect(fixture.componentInstance.requests.at(-1)).not.toContain('expandTerms');
  });

  it('marks the screen to be checked on every event in it, even one that is not let through to the view', () => {
    const fixture = TestBed.createComponent(RowsHostComponent);
    fixture.detectChanges();
    const markForCheck = vi.spyOn(Object.getPrototypeOf(fixture.debugElement.injector.get(ChangeDetectorRef)), 'markForCheck');
    const el: HTMLElement = fixture.nativeElement;
    const button = el.querySelector('button.more') as HTMLElement;
    button.addEventListener('click', e => e.stopPropagation());
    markForCheck.mockClear();

    button.click();
    expect(markForCheck).toHaveBeenCalled();
    markForCheck.mockClear();
    el.querySelector('tr.element-row mat-checkbox input').dispatchEvent(new Event('change', { bubbles: true }));
    expect(markForCheck).toHaveBeenCalled();
    markForCheck.mockRestore();
  });
});
