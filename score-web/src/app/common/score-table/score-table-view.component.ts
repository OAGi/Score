import { animate, state, style, transition, trigger } from '@angular/animations';
import { afterNextRender, AfterContentInit, booleanAttribute, ChangeDetectionStrategy, ChangeDetectorRef, Component, computed, DestroyRef, ElementRef, forwardRef, contentChild, contentChildren, inject, NgZone, Injector, input, output, isDevMode, OnInit, effect, signal, untracked, viewChild, viewChildren } from '@angular/core';
import { AsyncPipe, Location, NgClass, NgTemplateOutlet } from '@angular/common';
import { TranslatePipe } from '@ngx-translate/core';
import { HttpParams } from '@angular/common/http';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { DataSource, SelectionModel } from '@angular/cdk/collections';
import { MatPaginator } from '@angular/material/paginator';
import { ScorePaginator } from '../score-paginator/score-paginator.component';
import { MatSort, SortDirection } from '@angular/material/sort';
import { MatTable, MatTableDataSource } from '@angular/material/table';
import { MatMultiSort, MatMultiSortTableDataSource, TableData, MatMultiSortHeaderComponent, MatMultiSortTableSettingsComponent } from 'ngx-mat-multi-sort';
import { Observable, ReplaySubject } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { CorrectedPageResponse, RelatedQuery } from '../../basis/basis';
import { AccountListService } from '../../account-management/domain/account-list.service';

import { SearchBarComponent } from '../search-bar/search-bar.component';
import { CorrectedQueryComponent } from '../list-search/corrected-query.component';
import { ScoreTableColumnResizeDirective } from '../score-table-column-resize/score-table-column-resize.directive';
import { initFilter } from '../utility';
import { ScoreTableViewRef } from './score-table-view.token';
import { ScoreColumnDefDirective, ScoreDefaultHeaderDirective, ScoreHeaderCellDirective } from './score-column-def.directive';
import { ScoreTableDirective } from './score-table.directive';
import { ScoreCompactDefDirective } from './score-compact-def.directive';
import { ScoreDetailDefDirective } from './score-detail-def.directive';
import { DateRange, emptyQuery, QuerySort, queryFromUrl, queryToHttpParams, queryToUrl, TableFilterValue, TableQuery } from './table-query';
import { TableColumnsState } from './table-columns-state';
import { TableDef, TableFilterDef, TableFilterOption } from './table-def';
import { ColumnSelectorComponent } from '../column-selector/column-selector.component';
import { A11yModule } from '@angular/cdk/a11y';
import { BidiModule } from '@angular/cdk/bidi';
import { ObserversModule } from '@angular/cdk/observers';
import { OverlayModule } from '@angular/cdk/overlay';
import { PlatformModule } from '@angular/cdk/platform';
import { PortalModule } from '@angular/cdk/portal';
import { ScrollingModule } from '@angular/cdk/scrolling';
import { CdkStepperModule } from '@angular/cdk/stepper';
import { CdkTableModule } from '@angular/cdk/table';
import { MatAutocompleteModule } from '@angular/material/autocomplete';
import { MatBadgeModule } from '@angular/material/badge';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatCardModule } from '@angular/material/card';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatChipsModule } from '@angular/material/chips';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MatDialogModule } from '@angular/material/dialog';
import { MatExpansionModule } from '@angular/material/expansion';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatGridListModule } from '@angular/material/grid-list';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatListModule } from '@angular/material/list';
import { MatMenuModule } from '@angular/material/menu';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatRadioModule } from '@angular/material/radio';
import { MatRippleModule } from '@angular/material/core';
import { MatSelectModule } from '@angular/material/select';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatSliderModule } from '@angular/material/slider';
import { MatSortModule } from '@angular/material/sort';
import { MatSnackBarModule } from '@angular/material/snack-bar';
import { MatStepperModule } from '@angular/material/stepper';
import { MatTableModule } from '@angular/material/table';
import { MatMultiSortModule } from 'ngx-mat-multi-sort';
import { MatTreeModule } from '@angular/material/tree';
import { MatPaginatorModule } from '@angular/material/paginator';
import { MatTabsModule } from '@angular/material/tabs';
import { MatToolbarModule } from '@angular/material/toolbar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatNativeDateModule } from '@angular/material/core';
import { MatIconButtonSizesModule } from 'mat-icon-button-sizes';
import { NgxMatSelectSearchModule } from 'ngx-mat-select-search';

/**
 * A table with everything around it, as a self-contained component: search bar and advanced filters, column selector,
 * sortable/resizable table, row selection, paginator, loading indicator and the query state in the URL (`q=`).
 * It knows nothing about the page around it, so it can be put in `score-list-page`, `score-detail-page`,
 * a wizard step or a dialog alike.
 *
 * ```html
 * <score-table-view [table]="columns" [load]="load" [selection]="selection" [rowKey]="rowKey">
 *   <ng-container scoreColumnDef="name">
 *     <td score-cell *scoreCellDef="let row">...</td>
 *   </ng-container>
 * </score-table-view>
 * ```
 * Columns, filters and the endpoint's parameter convention all come from the table definition (`defineTable`);
 * the screen only gives the loader and the cell templates of the columns.
 *
 * A row can have a detail row that opens under it when it is clicked (`*scoreDetailDef`), a class (`rowClass`) and a click
 * handler (`rowClick`). Fixed columns (`fixed` in the definition) are shown beside the selectable ones, like the checkbox column.
 *
 * In a dialog: `[syncUrl]="false"` keeps the URL out of it, `singleSelect` lets one row be chosen, `[extraParams]`/`[ready]` bring the
 * parameters that the screen decides (and holds the first load back until they are there), and the screen can put its own things
 * before the search box (`[searchPrefix]`, with `advancedSearchOffset` as wide as it) and among the advanced filters (`[advancedFilters]`).
 *
 * `multiSort` sorts by several columns (`MatMultiSort`, with the sort chips of `ngx-mat-multi-sort`) instead of one (`MatSort`).
 * It is read once, when the view is created.
 */
@Component({
  animations: [
    trigger('detailExpand', [
      state('collapsed', style({ height: '0px', minHeight: '0' })),
      state('expanded', style({ height: '*' })),
      transition('expanded <=> collapsed', animate('225ms cubic-bezier(0.4, 0.0, 0.2, 1)')),
    ]),
  ],
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [CorrectedQueryComponent, A11yModule, BidiModule, ObserversModule, OverlayModule, PlatformModule, PortalModule, ScrollingModule, CdkStepperModule, CdkTableModule, MatAutocompleteModule, MatBadgeModule, MatButtonModule, MatButtonToggleModule, MatCardModule, MatCheckboxModule, MatChipsModule, MatDatepickerModule, MatDialogModule, MatExpansionModule, MatFormFieldModule, MatGridListModule, MatIconModule, MatInputModule, MatListModule, MatMenuModule, MatProgressBarModule, MatProgressSpinnerModule, MatRadioModule, MatRippleModule, MatSelectModule, MatSidenavModule, MatSlideToggleModule, MatSliderModule, MatSortModule, MatSnackBarModule, MatStepperModule, MatTableModule, MatMultiSortModule, MatTreeModule, MatPaginatorModule, MatTabsModule, MatToolbarModule, MatTooltipModule, MatNativeDateModule, MatIconButtonSizesModule, NgxMatSelectSearchModule,
    AsyncPipe, NgClass, NgTemplateOutlet, ScoreDefaultHeaderDirective, ScoreHeaderCellDirective, ScoreTableDirective, FormsModule, ReactiveFormsModule,
    MatMultiSort,
    MatMultiSortHeaderComponent,
    MatMultiSortTableSettingsComponent,
    ColumnSelectorComponent,
    SearchBarComponent,
    ScoreTableColumnResizeDirective, TranslatePipe, ScorePaginator
],
  providers: [{ provide: ScoreTableViewRef, useExisting: forwardRef(() => ScoreTableViewComponent) }],
  selector: 'score-table-view',
  styleUrl: './score-table-view.component.css',
  templateUrl: './score-table-view.component.html'
})
export class ScoreTableViewComponent<T = any> implements OnInit, AfterContentInit {
  private readonly injector = inject(Injector);
  private readonly ngZone = inject(NgZone);
  private readonly destroyRef = inject(DestroyRef);
  private readonly changeDetector = inject(ChangeDetectorRef);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly location = inject(Location);

  /** Column state (from `createTableColumns`) of the defined table. */
  readonly table = input.required<TableColumnsState<TableDef>>();
  /** Fetches a page. The parameters are already in the endpoint's convention (see the definition). */
  readonly load = input.required<(params: HttpParams) => Observable<CorrectedPageResponse<T>>>();
  /** Gives the table a checkbox column when set. */
  readonly selection = input<SelectionModel<any>>();
  readonly rowKey = input<(row: T) => any>(row => row);
  /** All the rows of a table whose rows the screen holds (see `inMemoryLoad`): the checkbox of the header selects them, not just the page. */
  readonly allRows = input<(() => readonly T[]) | null>(null);
  /** Rows that cannot be selected (e.g. in use). */
  readonly rowSelectable = input<(row: T) => boolean>(() => true);
  readonly unselectableTooltip = input('');
  readonly pageSizeOptions = input([10, 25, 50]);
  /** The direction of the first click on a sortable header. */
  readonly sortStart = input<'asc' | 'desc'>('desc');
  /** What the compact layout, which has no header row to show, says when there are no rows: what the table lists, e.g. 'No Account'. */
  readonly emptyMessage = input('No data');
  /** The width of the table (px) up to which a row is drawn by the screen's `scoreCompactDef` instead of by the columns. */
  readonly compactBelow = input(1024);
  /** Highlights the row under the pointer. */
  readonly rowHover = input(false, { transform: booleanAttribute });
  /** A table wider than the screen (many columns) scrolls sideways instead of cutting its cells. */
  readonly scrollable = input(false, { transform: booleanAttribute });
  /** The choices of the `select` filters that have no `options` in the definition, by the filter's key. */
  readonly filterOptions = input<Record<string, readonly TableFilterOption[]>>({});
  /**
   * Columns that the screen does not show (e.g. a menu column for a role, or a column of a shared definition that the screen has no use for).
   * Their column definitions are still needed.
   */
  readonly hiddenColumns = input<readonly string[]>([]);
  /** A class (or classes) for a row, e.g. for an invalid one. */
  readonly rowClass = input<(row: T) => string | string[] | Record<string, boolean> | null | undefined>(() => null);
  /** A click on a row (a click also opens the detail row, and selects the row if the table has `selection`). */
  readonly rowClick = output<T>();
  /** Whether a click on a row selects it, when the table has `selection`. */
  readonly selectOnRowClick = input(true, { transform: booleanAttribute });
  /** Only one row can be selected. */
  readonly singleSelect = input(false, { transform: booleanAttribute });
  /** `false` leaves the checkbox that selects all rows out of the header. */
  readonly selectAll = input(true, { transform: booleanAttribute });
  /**
   * Whether the query state lives in the URL (`q=`): read when the view is created, written with every search.
   * A view in a dialog has to leave it out.
   */
  readonly syncUrl = input(true, { transform: booleanAttribute });
  /**
   * Parameters that the screen decides, e.g. the library and release a list belongs to. They go to the loader with the rest;
   * a change searches again (from the first page). A `null`/`undefined` value leaves the parameter out.
   */
  readonly extraParams = input<Record<string, string | null | undefined>>({});
  /** The screen is busy with something else (e.g. an action on the selected row): shows the loading indicator too. */
  readonly busy = input(false);
  /** `false` holds back the first load until the screen has what `extraParams` needs. */
  readonly ready = input(true);
  /** Take the page index from the response (an endpoint that corrects the page it is asked for). */
  readonly pageFromResponse = input(false, { transform: booleanAttribute });
  /** Left space of the advanced search, as wide as what the screen puts before the search box (`[searchPrefix]`). */
  readonly advancedSearchOffset = input('3rem');
  /** The branch selector in front of the search box is wide (more than one): it goes to a line above on a tablet too. */
  readonly searchPrefixWide = input(false, { transform: booleanAttribute });
  /** `false` leaves out the column selector (and the `[toolbar]` content with it): the columns cannot be chosen. */
  readonly columnSelector = input(true, { transform: booleanAttribute });
  /**
   * A search by text has no order of its own to keep: typing in the search box leaves the table unsorted, so that the
   * server lists the closest matches first, and erasing the text brings back the default sort.
   */
  readonly searchClearsSort = input(false, { transform: booleanAttribute });
  /** The search box is read only: what it says is given by the screen (`setFilter`), and cannot be changed. */
  readonly searchDisabled = input(false, { transform: booleanAttribute });
  /** The advanced search is open at first, unless the URL says that it was left closed (it is open there when it was left open). */
  readonly advancedSearchOpen = input(false, { transform: booleanAttribute });
  /** Sort by several columns instead of one. Not changeable after the view is created. */
  readonly multiSort = input(false, { transform: booleanAttribute });
  /** The chips of the sorts above the table of a `multiSort`. */
  readonly multiSortSettings = input(true, { transform: booleanAttribute });

  private readonly columnDefs = contentChildren(ScoreColumnDefDirective);
  /** The detail row of every row; the rows have none without it. */
  private readonly givenDetailDef = contentChild(ScoreDetailDefDirective);
  /** The compact row is all there is to a row: nothing opens under it. */
  protected readonly detailDef = computed(() => this.compact() ? undefined : this.givenDetailDef());
  protected readonly compactDef = contentChild(ScoreCompactDefDirective);
  private readonly tableWrapper = viewChild<ElementRef<HTMLElement>>('tableWrapper');
  private readonly tableWidth = signal(0);
  private readonly tableScroll = viewChild<ElementRef<HTMLElement>>('tableScroll');
  /** A `scrollable` table has columns out of view at the left / at the right: the frame draws a shadow there. */
  protected readonly moreStart = signal(false);
  protected readonly moreEnd = signal(false);
  /** The table is too narrow for its columns, and the screen says how to draw a row then. */
  protected readonly compact = computed(() => !!this.compactDef() && this.tableWidth() > 0 && this.tableWidth() <= this.compactBelow());
  /** The row whose detail row is open. */
  readonly expanded = signal<T | null>(null);
  private readonly paginator = viewChild.required(MatPaginator);
  /** The search bar; a table without a search box or filters has none. */
  private readonly searchBar = viewChild(SearchBarComponent);
  private readonly resizers = viewChildren(ScoreTableColumnResizeDirective);

  /** Rows of the table: `MatTableDataSource`, or for `multiSort` the one of `ngx-mat-multi-sort`. */
  dataSource: DataSource<T> & { data: T[] } = new MatTableDataSource<T>();
  readonly loading = signal(false);
  /** Set when the list is of another search term than the requested one (`CorrectedPageResponse.correctedQuery`). */
  protected readonly correction = signal<{ requested: string; shown: string } | null>(null);
  /** The other terms that the list was searched for as well (`CorrectedPageResponse.alsoSearchedAs`), such as an abbreviation. */
  protected readonly alsoSearched = signal<RelatedQuery[]>([]);
  /** The search term that was chosen to be searched as it is written; another term is searched with the others again. */
  private asWrittenTerm = '';
  /** The next URL of the list is a new entry of the history, so that the browser goes back to the list as it was. */
  private pushNextUrl = false;
  /** The state of the sorts of a `multiSort`, which `mat-multi-sort-table-settings` works on. */
  readonly tableData = signal<TableData<T> | null>(null);
  private sort: MatSort;

  /** What the user is editing in the filter fields. */
  query: TableQuery;
  /** The filter values of the last search, e.g. for highlighting. */
  private appliedValues: Record<string, TableFilterValue> = {};

  /** The columns that the screen gave no header cell: they get the default one. */
  protected readonly defaultHeaderColumns = computed(() => this.columnDefs().filter(c => !c.headerCellDef()));

  /** The columns that the compact row has taken over, which are not shown beside it. */
  private readonly compactHidden = computed(() => this.compact() ? this.compactDef()?.hide() ?? [] : []);

  /** The compact row takes the place of the selectable columns; the checkbox and the fixed columns (e.g. a row menu) stay. */
  readonly displayedColumns = computed(() => {
    const shown = (id: string) => !this.hiddenColumns().includes(id) && !this.compactHidden().includes(id);
    return [
      ...(this.selection() ? ['select'] : []),
      ...this.table().fixed('start').filter(shown),
      ...(this.compact() ? ['compact'] : this.table().displayed().filter(shown)),
      ...this.table().fixed('end').filter(shown)
    ];
  });

  /** The choices of every `updater` filter, which the select search narrows. */
  readonly updaterFilters: Record<string, { ctrl: FormControl; options: ReplaySubject<string[]> }> = {};
  protected initialAdvancedSearch = false;
  private started = false;
  private loaded = false;

  constructor() {
    // A cell is declared by the screen but drawn here, so an event in it does not mark the screen's own view as changed: what the screen
    // shows from the state that the cell changes (e.g. a button enabled by a checkbox) would be stale. Capturing the events (a checkbox
    // stops them from bubbling) marks this view and everything above it, the screen included.
    const host: HTMLElement = inject(ElementRef).nativeElement;
    const markForCheck = () => this.changeDetector.markForCheck();
    for (const type of ['click', 'change', 'input', 'keydown']) {
      host.addEventListener(type, markForCheck, true);
      this.destroyRef.onDestroy(() => host.removeEventListener(type, markForCheck, true));
    }
    // The rows are drawn in the table, which is OnPush: a checkbox that the selection changes is drawn on the next change only, so a
    // click on a row would need another click to show. Draw the rows as soon as the selection changes.
    effect(onCleanup => {
      const subscription = this.selection()?.changed.subscribe(() => {
        if (this.started) {
          this.changeDetector.detectChanges();
        }
      });
      onCleanup(() => subscription?.unsubscribe());
    });
    // The table is in an `@if`, so its sort is known only after the first render. After-render hooks run outside the Angular zone:
    // what is started there (the request, and so the rows with their links) would be in the root zone, and a click on a row link would
    // then start the navigation, and so create the next screen, outside the zone, where nothing a click changes is drawn.
    afterNextRender(() => this.ngZone.run(() => this.start()));
    // The width of the table decides between the columns and the compact row.
    afterNextRender(() => {
      const wrapper = this.tableWrapper()?.nativeElement;
      if (wrapper && typeof ResizeObserver !== 'undefined') {
        const observer = new ResizeObserver(() => this.tableWidth.set(wrapper.clientWidth));
        observer.observe(wrapper);
        this.destroyRef.onDestroy(() => observer.disconnect());
      }
    });
    // The shadows at the sides of a `scrollable` table: where the columns go on out of view.
    effect(onCleanup => {
      const scroller = this.tableScroll()?.nativeElement;
      if (!scroller || !this.scrollable()) {
        this.moreStart.set(false);
        this.moreEnd.set(false);
        return;
      }
      const update = () => {
        this.moreStart.set(scroller.scrollLeft > 1);
        this.moreEnd.set(scroller.scrollLeft + scroller.clientWidth < scroller.scrollWidth - 1);
      };
      update();
      scroller.addEventListener('scroll', update, { passive: true });
      // The columns change the width of the table (a resize, a reset, a column shown), and so does the window the width of the frame.
      const observer = typeof ResizeObserver !== 'undefined' ? new ResizeObserver(update) : undefined;
      observer?.observe(scroller);
      Array.from(scroller.children).forEach(child => observer?.observe(child));
      onCleanup(() => {
        scroller.removeEventListener('scroll', update);
        observer?.disconnect();
      });
    });
    // The screen decides again: search again.
    effect(() => {
      this.extraParams();
      untracked(() => {
        if (this.loaded) {
          this.onSearch();
        }
      });
    });
    // The first load waits until the screen is ready.
    effect(() => {
      if (this.ready()) {
        untracked(() => this.startLoading());
      }
    });
    // The sort chips list the columns that the user has chosen.
    effect(() => {
      const tableData = this.tableData();
      if (tableData) {
        tableData.displayedColumns = this.table().displayed();
      }
    });
  }

  /** The search boxes of the `select` filters that are `searchable`. */
  readonly selectSearch: Record<string, FormControl> = {};

  /** The choices of a `select` filter that are shown now: all of them, or those that the search box matches. */
  protected visibleOptions(f: TableFilterDef): readonly TableFilterOption[] {
    const all = (f as { options?: readonly TableFilterOption[] }).options ?? this.filterOptions()[f.key] ?? [];
    const text = (this.selectSearch[f.key]?.value ?? '').toLowerCase();
    return text ? all.filter(o => o.label.toLowerCase().includes(text)) : all;
  }

  /** The advanced search is offered when there is a filter to show in it (a hidden one does not count). */
  get hasAdvancedSearch(): boolean {
    return !!this.def.filters?.some(f => !f.hidden);
  }

  protected onSearchModelChange(value: string) {
    const erased = !value && !!this.query.values[this.def.search.key];
    this.query.values[this.def.search.key] = value;
    if (!this.searchClearsSort()) {
      return;
    }
    if (value) {
      this.setSorts([]);
    } else if (erased && this.currentSorts().length === 0) {
      // The text has just been erased (the box also reports the empty value that it starts with), and no column
      // has been chosen since: the table has its default order again.
      this.setSorts(emptyQuery(this.def).sorts);
    }
  }

  /** Sorts the table by a column (none: `''`) from now on, without searching: the screen searches (`onSearch`). */
  setSort(active: string, direction: SortDirection) {
    this.setSorts(active ? [{ active, direction }] : []);
  }

  /** Like `setSort`, with all the sorts of a `multiSort`; a table of one sort takes the first. */
  private setSorts(sorts: QuerySort[]) {
    const tableData = this.tableData();
    if (tableData) {
      tableData.sortParams = sorts.map(s => s.active);
      tableData.sortDirs = sorts.map(s => s.direction as SortDirection);
      // The sort chips are drawn again when the columns are reported, which does not search.
      tableData.onColumnsChange().next(tableData.columns);
      return;
    }
    this.sort.active = sorts[0]?.active ?? '';
    this.sort.direction = (sorts[0]?.direction ?? '') as SortDirection;
  }

  /** Whether there is anything to search with. */
  get hasSearch(): boolean {
    return !!this.def.search || !!this.def.filters?.length;
  }

  get def(): TableDef {
    return this.table().def;
  }

  ngOnInit() {
    const paramMap = this.syncUrl() ? this.route.snapshot.queryParamMap : null;
    this.query = queryFromUrl(this.def, paramMap?.get('q'), this.multiSort());
    if (this.query.asWritten && this.def.search) {
      this.asWrittenTerm = '' + (this.query.values[this.def.search.key] ?? '');
    }
    if (this.syncUrl()) {
      // Back and forward in the history show the list as it was, with or without the terms that mean the same.
      const subscription = this.location.subscribe(event => this.onHistoryChange(event.url ?? ''));
      this.destroyRef.onDestroy(() => subscription.unsubscribe());
    }
    const advancedSearch = paramMap?.get('adv_ser');
    this.initialAdvancedSearch = advancedSearch === 'true' || (this.advancedSearchOpen() && advancedSearch !== 'false');

    const paginator = this.paginator();
    paginator.pageIndex = this.query.pageIndex;
    paginator.pageSize = this.query.pageSize;
    paginator.length = 0;

    (this.def.filters ?? []).filter(f => f.type === 'select' && f.searchable).forEach(f => this.selectSearch[f.key] = new FormControl());
    const updaters = (this.def.filters ?? []).filter(f => f.type === 'updater');
    if (updaters.length > 0) {
      // Only a table with an updater filter needs the accounts.
      updaters.forEach(f => this.updaterFilters[f.key] = { ctrl: new FormControl(), options: new ReplaySubject<string[]>(1) });
      this.injector.get(AccountListService).getAccountNames().subscribe(loginIds => {
        updaters.forEach(f => initFilter(this.updaterFilters[f.key].ctrl, this.updaterFilters[f.key].options, [...loginIds]));
      });
    }
  }

  /** Once the table exists: connects the sort and loads the first page. */
  private start() {
    const sort = this.sort;
    // Prevent the sorting event from being triggered if any columns are currently resizing.
    const originalSort = sort.sort;
    sort.sort = (sortChange) => {
      if (this.resizers().some(e => e.resizing)) {
        return;
      }
      originalSort.apply(sort, [sortChange]);
    };

    if (sort instanceof MatMultiSort) {
      const tableData = new TableData<T>(this.def.columns.map(c => ({ id: c.id, name: c.sortLabel ?? c.label })), {});
      this.dataSource = new MatMultiSortTableDataSource<T>(sort, false);
      tableData.dataSource = this.dataSource as MatMultiSortTableDataSource<T>;
      const sorts = this.query.sorts;
      tableData.sortParams = sorts.map(s => s.active);
      tableData.sortDirs = sorts.map(s => s.direction);
      tableData.sortObservable.subscribe(() => this.onSearch());
      this.tableData.set(tableData);
    } else {
      sort.sortChange.subscribe(() => this.onSearch());
    }

    this.started = true;
    this.startLoading();
  }

  /** The first load, once the table exists and the screen is ready. */
  private startLoading() {
    if (this.started && !this.loaded && this.ready()) {
      this.loaded = true;
      this.reload(true);
    }
  }

  registerTable(table: MatTable<any>, sort: MatSort) {
    this.sort = sort;
    // The column definitions are written by the screen, outside of the table: hand them over.
    for (const columnDef of this.columnDefs()) {
      table.addColumnDef(columnDef.columnDef);
    }
    this.destroyRef.onDestroy(() => this.columnDefs().forEach(c => table.removeColumnDef(c.columnDef)));
  }

  initialSorts(): QuerySort[] {
    return this.query.sorts;
  }

  /** The table's `(matSortChange)` of a `multiSort`: the sorts are in `TableData`. */
  protected onMultiSortChange() {
    this.tableData()?.onSortEvent();
  }

  ngAfterContentInit() {
    if (!isDevMode()) {
      return;
    }
    const defined = [...this.def.columns.map(c => c.id), ...(this.def.fixed ?? []).map(c => c.id)];
    const given = this.columnDefs().map(c => c.id);
    const missing = defined.filter(id => !given.includes(id));
    const unknown = given.filter(id => !defined.includes(id));
    if (missing.length > 0 || unknown.length > 0) {
      throw new Error(`score-table-view '${this.def.storageKey}': missing scoreColumnDef for [${missing}], ` +
        `scoreColumnDef of undefined column [${unknown}].`);
    }
  }

  /** What the default header needs to know about a column of the definition or a fixed one. */
  protected columnOf(id: string): { label?: string; header?: string; sortable?: boolean } {
    return this.def.columns.find(c => c.id === id) ?? this.def.fixed?.find(c => c.id === id);
  }

  matSort(): MatSort {
    return this.sort;
  }

  /** The sorts as the table has them now. */
  private currentSorts(): QuerySort[] {
    const tableData = this.tableData();
    if (tableData) {
      return tableData.sortParams.map((active, i) => ({ active, direction: tableData.sortDirs[i] }));
    }
    return this.sort.active ? [{ active: this.sort.active, direction: this.sort.direction }] : [];
  }

  /** The search term that the shown list is of: the one of the last search, or its correction. */
  shownSearchTerm(): string {
    return this.correction()?.shown ?? (this.def.search ? this.applied(this.def.search.key) ?? '' : '');
  }

  /** A filter value of the last search (not what is being typed). */
  applied(key: string): any {
    return this.appliedValues[key];
  }

  /**
   * Searches again for the term that the list is of, as it is written, without the other terms that were searched as
   * well. When the list is of the correction of the typed term, that is the term shown in the link and searched.
   */
  protected onSearchOnly() {
    this.query.asWritten = true;
    if (this.def.search) {
      const shown = this.correction()?.shown;
      if (shown) {
        this.query.values[this.def.search.key] = shown;
      }
    }
    this.asWrittenTerm = this.def.search ? '' + (this.query.values[this.def.search.key] ?? '') : '';
    this.pushNextUrl = true;
    this.onSearch();
  }

  /** The browser went back or forward to another URL of this list: the list is of the term as written, or not, as that URL says. */
  private onHistoryChange(url: string) {
    const asWritten = queryFromUrl(this.def, this.router.parseUrl(url).queryParamMap.get('q'), this.multiSort()).asWritten;
    if (this.started && asWritten !== this.query.asWritten) {
      this.query.asWritten = asWritten;
      this.pushNextUrl = false;
      this.reload();
    }
  }

  onSearch() {
    this.paginator().pageIndex = 0;
    this.reload();
  }

  onPage() {
    this.reload();
  }

  reload(isInit = false) {
    this.loading.set(true);

    this.query.sorts = this.currentSorts();
    this.query.pageIndex = this.paginator().pageIndex;
    this.query.pageSize = this.paginator().pageSize;

    let params = queryToHttpParams(this.def, this.query);
    for (const [name, value] of Object.entries(this.extraParams())) {
      if (value !== null && value !== undefined) {
        params = params.set(name, value);
      }
    }

    const requestedQuery = this.def.search ? params.get(this.def.search.key) ?? '' : '';
    if (this.query.asWritten && requestedQuery !== this.asWrittenTerm) {
      this.query.asWritten = false;
      params = params.delete('expandTerms');
    }

    let stepsBack = false;
    this.load()(params).pipe(
      finalize(() => {
        if (!stepsBack) {
          this.loading.set(false);
        }
      })
    ).subscribe({
      next: resp => {
        // The page may be gone, e.g. when all of its rows have been discarded: load the last page that is left.
        if (!this.pageFromResponse() && resp.list.length === 0 && this.query.pageIndex > 0) {
          const lastPageIndex = Math.max(Math.ceil(resp.length / this.query.pageSize) - 1, 0);
          if (resp.length > 0 && lastPageIndex < this.query.pageIndex) {
            stepsBack = true;
            this.paginator().pageIndex = lastPageIndex;
            this.reload(isInit);
            return;
          }
          if (resp.length === 0) {
            this.paginator().pageIndex = this.query.pageIndex = 0;
          }
        }
        this.paginator().length = resp.length;
        if (this.pageFromResponse()) {
          this.paginator().pageIndex = resp.page;
        }
        this.dataSource.data = resp.list;
        this.correction.set(resp.correctedQuery ? { requested: requestedQuery, shown: resp.correctedQuery } : null);
        this.alsoSearched.set(resp.alsoSearchedAs ?? []);
        this.appliedValues = structuredClone(this.query.values);
        if (isInit || !this.syncUrl()) {
          this.pushNextUrl = false;
        }

        if (!isInit && this.syncUrl()) {
          const path = this.router.url.split('?')[0];
          const url = queryToUrl(this.def, this.query, this.multiSort()) + '&adv_ser=' + (this.searchBar()?.showAdvancedSearch ?? false);
          if (this.pushNextUrl) {
            this.location.go(path, url);
          } else {
            this.location.replaceState(path, url);
          }
          this.pushNextUrl = false;
        }
      },
      error: () => {
        this.pushNextUrl = false;
        this.dataSource.data = [];
        this.correction.set(null);
        this.alsoSearched.set([]);
      }
    });
  }

  /** Sets a filter by the screen (a hidden one, or from an action); searching is the screen's call (`reload` or `onSearch`). */
  setFilter(key: string, value: TableFilterValue) {
    this.query.values[key] = value;
  }

  /** The value of a filter as it is now (not as of the last search: that is `applied`); none before the view is initialized. */
  filterValue(key: string): TableFilterValue | undefined {
    return this.query?.values[key];
  }

  dateRange(key: string): DateRange {
    return this.query.values[key] as DateRange;
  }

  // --- rows ---
  /** A click on a row. */
  protected onRowClick(row: T) {
    this.rowClick.emit(row);
    if (this.detailDef()) {
      this.expanded.update(current => current === row ? null : row);
    }
    if (this.selection() && this.selectOnRowClick()) {
      this.toggle(row);
    }
  }

  /** A click on a detail row only selects. */
  protected onDetailClick(row: T) {
    if (this.selection() && this.selectOnRowClick()) {
      this.toggle(row);
    }
  }

  // --- selection ---
  isSelected(row: T): boolean {
    return this.selection().isSelected(this.rowKey()(row));
  }

  /** Whether all the rows that can be selected are. Only the shown rows count: the selection may also hold the rows of other pages. */
  isAllSelected(): boolean {
    const rows = this.selectableRows().filter(row => this.rowSelectable()(row));
    return rows.length > 0 && rows.every(row => this.isSelected(row));
  }

  /** Whether some, but not all, of the rows that can be selected are. */
  isSomeSelected(): boolean {
    return !this.isAllSelected() && this.selectableRows().some(row => this.rowSelectable()(row) && this.isSelected(row));
  }

  masterToggle() {
    const rows = this.selectableRows().filter(row => this.rowSelectable()(row));
    if (this.isAllSelected()) {
      // Only the shown rows: the rows of other pages stay selected.
      this.selection().deselect(...rows.map(row => this.rowKey()(row)));
    } else {
      // One call, so `changed` is emitted once: a call per row would draw the whole table once per row.
      this.selection().select(...rows.map(row => this.rowKey()(row)));
    }
  }

  /** The rows that the checkbox of the header selects: the page, or all of them for a table of `allRows`. */
  private selectableRows(): readonly T[] {
    return this.allRows()?.() ?? this.dataSource.data;
  }

  select(row: T) {
    if (this.rowSelectable()(row)) {
      if (this.singleSelect()) {
        this.selection().clear();
      }
      this.selection().select(this.rowKey()(row));
    }
  }

  toggle(row: T) {
    if (this.isSelected(row)) {
      this.selection().deselect(this.rowKey()(row));
    } else {
      this.select(row);
    }
  }
}
