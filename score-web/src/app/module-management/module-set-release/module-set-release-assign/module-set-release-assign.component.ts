import { SelectionModel } from '@angular/cdk/collections';
import { Location, NgStyle } from '@angular/common';
import { Component, OnInit, ViewChild, inject, ChangeDetectionStrategy, DestroyRef } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatSort, MatSortHeader } from '@angular/material/sort';
import { MatTableDataSource, MatTable, MatColumnDef, MatHeaderCellDef, MatHeaderCell, MatCellDef, MatCell, MatHeaderRowDef, MatHeaderRow, MatRowDef, MatRow } from '@angular/material/table';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { finalize, switchMap } from 'rxjs/operators';
import { AuthService } from '../../../authentication/auth.service';
import { ConfirmDialogService } from '../../../common/confirm-dialog/confirm-dialog.service';
import { AssignableMap, AssignableNode } from '../../../release-management/domain/release';
import { ReleaseService } from '../../../release-management/domain/release.service';
import { ModuleElement, ModuleSetReleaseDetails, Tile } from '../../domain/module';
import { ModuleService } from '../../domain/module.service';
import { ModuleFinderComponent } from '../../module-finder/module-finder.component';
import { MatPaginator } from '@angular/material/paginator';
import { UserToken } from '../../../authentication/domain/auth';
import { WebPageInfoService } from '../../../basis/basis.service';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { MatToolbar } from '@angular/material/toolbar';
import { MatCard, MatCardContent } from '@angular/material/card';
import { MatIcon } from '@angular/material/icon';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatSelect } from '@angular/material/select';
import { FormsModule } from '@angular/forms';
import { MatOption } from '@angular/material/autocomplete';
import { MatInput } from '@angular/material/input';
import { MatCheckbox } from '@angular/material/checkbox';
import { MatButton } from '@angular/material/button';
import { MatTooltip } from '@angular/material/tooltip';
import { DateAgoPipe, SeparatePipe } from '../../../common/utility';
import { matchesName, rankByName, searchedDen } from '../../../common/list-search/name-search';
import { SpellingCorrectionService } from '../../../common/list-search/spelling-correction';
import { CorrectedQueryComponent, QueryCorrection } from '../../../common/list-search/corrected-query.component';
import { Subject, timer } from 'rxjs';
import { map as toResult, switchMap as switchTo } from 'rxjs/operators';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

/** How long the typing has to pause before the spelling of a DEN that finds nothing is corrected. */
const SPELLING_CORRECTION_DELAY = 500;

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [CorrectedQueryComponent, ModuleFinderComponent, MatProgressSpinner, MatToolbar, MatCard, MatCardContent, MatIcon, MatFormField, MatLabel, MatSelect, FormsModule, MatOption, MatInput, MatTable, MatSort, MatColumnDef, MatHeaderCellDef, MatHeaderCell, MatCheckbox, MatCellDef, MatCell, MatSortHeader, NgStyle, RouterLink, MatHeaderRowDef, MatHeaderRow, MatRowDef, MatRow, MatPaginator, MatButton, MatTooltip, DateAgoPipe, SeparatePipe],
  selector: 'score-module-set-assign',
  styleUrl: './module-set-release-assign.component.css',
  templateUrl: './module-set-release-assign.component.html'
})
export class ModuleSetReleaseAssignComponent implements OnInit {
  private moduleService = inject(ModuleService);
  private releaseService = inject(ReleaseService);
  private location = inject(Location);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private snackBar = inject(MatSnackBar);
  private dialog = inject(MatDialog);
  private auth = inject(AuthService);
  private confirmDialogService = inject(ConfirmDialogService);
  webPageInfo = inject(WebPageInfoService);

  title = 'Edit Module Set Release';
  displayedColumns = ['checkbox', 'type', 'state', 'den', 'timestamp'];
  ccTypes = ['ACC', 'ASCCP', 'BCCP', 'DT', 'CODE_LIST', 'AGENCY_ID_LIST', 'XBT'];
  workingStateList = ['WIP', 'Draft', 'Candidate', 'ReleaseDraft', 'Published', 'Deleted'];
  isUpdating: boolean;
  moduleSetRelease: ModuleSetReleaseDetails = new ModuleSetReleaseDetails();

  tiles: Tile[] = [];
  rootElement: ModuleElement;
  selectedModuleElement: ModuleElement;

  leftDataSource = new MatTableDataSource<AssignableNode>();
  leftSelection = new SelectionModel<AssignableNode>(true, []);
  leftFilteredValues = { types: [], states: [], den: '' };

  rightDataSource = new MatTableDataSource<AssignableNode>();
  rightSelection = new SelectionModel<AssignableNode>(true, []);
  rightFilteredValues = { types: [], states: [], den: '' };

  private readonly spellingCorrection = inject(SpellingCorrectionService);
  private readonly destroyRef = inject(DestroyRef);
  /** Set when a table is of another DEN than the typed one. */
  leftCorrection: QueryCorrection | null = null;
  rightCorrection: QueryCorrection | null = null;
  /** A table has been filtered: its spelling is corrected once the typing pauses. */
  private readonly leftFiltered = new Subject<void>();
  private readonly rightFiltered = new Subject<void>();

  @ViewChild('leftSort', { static: true }) leftSort: MatSort;
  @ViewChild('leftPaginator', { static: true }) leftPaginator: MatPaginator;
  @ViewChild('rightSort', { static: true }) rightSort: MatSort;
  @ViewChild('rightPaginator', { static: true }) rightPaginator: MatPaginator;

  ngOnInit(): void {
    this.leftDataSource = new MatTableDataSource<AssignableNode>();
    this.leftDataSource.sort = this.leftSort;
    this.leftDataSource.paginator = this.leftPaginator;
    this.leftDataSource.filterPredicate = this.customFilterPredicate;

    this.rightDataSource = new MatTableDataSource<AssignableNode>();
    this.rightDataSource.sort = this.rightSort;
    this.rightDataSource.paginator = this.rightPaginator;
    this.rightDataSource.filterPredicate = this.customFilterPredicate;

    this.orderBySearch(this.leftDataSource);
    this.orderBySearch(this.rightDataSource);
    this.correctSpelling(this.leftFiltered, () => this.leftDataSource, () => this.leftFilteredValues,
      correction => this.leftCorrection = correction);
    this.correctSpelling(this.rightFiltered, () => this.rightDataSource, () => this.rightFilteredValues,
      correction => this.rightCorrection = correction);

    this.isUpdating = true;

    this.route.paramMap.pipe(
      switchMap((params: ParamMap) => {
        const moduleSetReleaseId = Number(params.get('moduleSetReleaseId'));
        return this.moduleService.getModuleSetReleaseDetails(moduleSetReleaseId);
      }))
      .subscribe(moduleSetRelease => {
        this.init(moduleSetRelease);

        forkJoin([
          this.moduleService.getModules(this.moduleSetRelease.moduleSet.moduleSetId),
          this.moduleService.getAssignable(this.moduleSetRelease.moduleSetReleaseId)
        ]).subscribe(([modules, assignable]) => {
          this.rootElement = modules as ModuleElement;
          this.tiles.push({ elements: this.rootElement.children, current: undefined });
          if (this.rootElement.children && this.rootElement.children.length > 0) {
            this.onClickElement(this.tiles[0], this.tiles[0].elements[0]);
          }
          this.leftDataSource.data = this.assignableMapToList(assignable);
          this.filterLeft();
          this.isUpdating = false;
        }, err => this.onLoadError(err));
      }, err => this.onLoadError(err));
  }

  /** The module set release is missing or not accessible: say why and go back to the list. */
  private onLoadError(err: any): void {
    this.isUpdating = false;
    this.snackBar.open(err?.status === 403 ? 'You do not have access permission.'
      : (err?.status === 404 ? 'The requested module set release is unavailable.' : 'Something\'s wrong.'), '', { duration: 3000 });
    this.router.navigateByUrl('/module_management/module_set_release');
  }

  ngAfterViewInit() {
    this.leftDataSource.sort = this.leftSort;
    this.rightDataSource.sort = this.rightSort;
  }

  init(moduleSetRelease: ModuleSetReleaseDetails) {
    this.moduleSetRelease = moduleSetRelease;
  }

  get userToken(): UserToken {
    return this.auth.getUserToken();
  }

  get roles(): string[] {
    const userToken = this.userToken;
    return (userToken) ? userToken.roles : [];
  }

  /** Whether the number of selected elements matches the total number of rows. */
  isAllSelected(selection: SelectionModel<AssignableNode>, dataSource: MatTableDataSource<AssignableNode>) {
    // By the rows themselves: the selection may hold rows that a filter hides.
    return dataSource.filteredData.every(row => selection.isSelected(row));
  }

  /** The selected rows that the filters show: only these are assigned or unassigned. */
  private shownSelection(selection: SelectionModel<AssignableNode>, dataSource: MatTableDataSource<AssignableNode>) {
    return selection.selected.filter(row => dataSource.filteredData.includes(row));
  }

  /** Selects all rows if they are not all selected; otherwise clear selection. */
  masterToggle(selection: SelectionModel<AssignableNode>, dataSource: MatTableDataSource<AssignableNode>) {
    this.isAllSelected(selection, dataSource) ?
      selection.clear() :
      dataSource.filteredData.forEach(row => this.select(row, selection));
  }

  select(row: AssignableNode, selection: SelectionModel<AssignableNode>) {
    selection.select(row);
  }

  toggle(row: AssignableNode, selection: SelectionModel<AssignableNode>) {
    if (this.isSelected(row, selection)) {
      selection.deselect(row);
    } else {
      this.select(row, selection);
    }
  }

  isSelected(row: AssignableNode, selection: SelectionModel<AssignableNode>) {
    return selection.isSelected(row);
  }

  onClickElement(tile: Tile, element: ModuleElement) {
    tile.current = element;
    if (!element.directory) {
      this.selectedModuleElement = element;
    }
    const tileIndex = this.tiles.indexOf(tile) + 1;
    if (this.tiles.length > tileIndex) {
      this.tiles.splice(tileIndex, this.tiles.length - tileIndex);
    }
    if (element.directory) {
      this.tiles.push({ elements: element.children.sort(this._moduleSort), current: undefined });
    } else {
      // The rows of the other module are not shown any more, so their selection must not be unassigned.
      this.rightSelection.clear();
      this.isUpdating = true;
      this.moduleService.getAssigned(this.moduleSetRelease.moduleSetReleaseId, element.moduleId)
        .pipe(finalize(() => {
          this.isUpdating = false;
        })).subscribe(resp => {
        this.rightDataSource.data = this.assignedMapToList(resp);
        this.filterRight();
      });
    }
  }

  _moduleSort(e1: ModuleElement, e2: ModuleElement): number {
    // @ts-ignore
    return e2.directory - e1.directory ? e2.directory - e1.directory : e1.name > e2.name ? 1 : -1;
  }

  assignableMapToList(map: AssignableMap): AssignableNode[] {
    const list = [];
    list.push(...this.mapToList(map.assignableXbtManifestMap));
    list.push(...this.mapToList(map.assignableAgencyIdListManifestMap));
    list.push(...this.mapToList(map.assignableCodeListManifestMap));
    list.push(...this.mapToList(map.assignableDtManifestMap));
    list.push(...this.mapToList(map.assignableBccpManifestMap));
    list.push(...this.mapToList(map.assignableAsccpManifestMap));
    list.push(...this.mapToList(map.assignableAccManifestMap));

    list.sort(this._sort);
    return list;
  }

  assignedMapToList(map: AssignableMap): AssignableNode[] {
    const list = [];
    list.push(...this.mapToList(map.assignedAccManifestMap));
    list.push(...this.mapToList(map.assignedAsccpManifestMap));
    list.push(...this.mapToList(map.assignedBccpManifestMap));
    list.push(...this.mapToList(map.assignedDtManifestMap));
    list.push(...this.mapToList(map.assignedCodeListManifestMap));
    list.push(...this.mapToList(map.assignedAgencyIdListManifestMap));
    list.push(...this.mapToList(map.assignedXbtManifestMap));

    list.sort(this._sort);
    return list;
  }

  mapToList(map: Map<number, AssignableNode>): AssignableNode[] {
    return Array.from(Object.keys(map)).map(key => {
      const node = map[key] as AssignableNode;
      node.visible = true;
      return node;
    });
  }

  _sort(a: AssignableNode, b: AssignableNode): number {
    const sortStateOrder = ['Candidate', 'Draft', 'WIP', 'Deleted'];
    const sortTypeOrder = ['ACC', 'ASCCP', 'BCCP', 'DT', 'CODE_LIST', 'AGENCY_ID_LIST', 'XBT'];
    if (sortStateOrder.indexOf(a.state) > sortStateOrder.indexOf(b.state)) {
      return 1;
    } else if (sortStateOrder.indexOf(a.state) < sortStateOrder.indexOf(b.state)) {
      return -1;
    } else {
      if (sortTypeOrder.indexOf(a.type) > sortTypeOrder.indexOf(b.type)) {
        return 1;
      } else {
        return -1;
      }
    }
  }

  sortList(list: AssignableNode[]) {
    list.sort(this._sort);
  }

  updateLeftFilterTypes(value) {
    this.leftFilteredValues.types = value;
    this.filterLeft();
  }

  updateLeftFilterStates(value) {
    this.leftFilteredValues.states = value;
    this.filterLeft();
  }

  updateLeftFilterDen(value) {
    this.leftFilteredValues.den = value;
    this.clearSortForSearch(this.leftSort, value);
    this.filterLeft();
  }

  updateRightFilterTypes(value) {
    this.rightFilteredValues.types = value;
    this.filterRight();
  }

  updateRightFilterStates(value) {
    this.rightFilteredValues.states = value;
    this.filterRight();
  }

  updateRightFilterDen(value) {
    this.rightFilteredValues.den = value;
    this.clearSortForSearch(this.rightSort, value);
    this.filterRight();
  }

  private filterLeft() {
    this.leftCorrection = null;
    this.leftDataSource.filter = JSON.stringify(this.leftFilteredValues);
    this.leftFiltered.next();
  }

  private filterRight() {
    this.rightCorrection = null;
    this.rightDataSource.filter = JSON.stringify(this.rightFilteredValues);
    this.rightFiltered.next();
  }

  /** A DEN search lists the closest DENs first, so it starts without the order of a column. */
  private clearSortForSearch(sort: MatSort, den: string) {
    if (den && sort) {
      sort.active = '';
      sort.direction = '';
    }
  }

  /** Without a column to sort by, the rows of a DEN search are listed with the closest DENs first. */
  private orderBySearch(dataSource: MatTableDataSource<AssignableNode>) {
    const sortByColumn = dataSource.sortData;
    dataSource.sortData = (rows, sort) => {
      if (sort.active && sort.direction) {
        return sortByColumn(rows, sort);
      }
      const den: string = dataSource.filter ? JSON.parse(dataSource.filter).den : '';
      return den.trim() ? rankByName(den, rows, row => searchedDen(row.den)) : rows;
    };
  }

  private correctSpelling(filtered: Subject<void>, dataSource: () => MatTableDataSource<AssignableNode>,
                          values: () => { types: string[], states: string[], den: string },
                          show: (correction: QueryCorrection | null) => void) {
    filtered.pipe(
      // A newer search also drops the correction of an older one that is on its way.
      switchTo(() => timer(SPELLING_CORRECTION_DELAY).pipe(switchTo(() => {
        const requested = values().den.trim();
        const withDen = (den: string) => JSON.stringify({ ...values(), den });
        return this.spellingCorrection.search(requested,
          den => dataSource().data.filter(row => this.customFilterPredicate(row, withDen(den))),
          found => found.length === 0,
          () => dataSource().data.map(row => row.den)
        ).pipe(toResult(search => ({ requested, withDen, correctedQuery: search.correctedQuery })));
      }))),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe(({ requested, withDen, correctedQuery }) => {
      if (correctedQuery) {
        dataSource().filter = withDen(correctedQuery);
        show({ requested, shown: correctedQuery });
      }
    });
  }

  public customFilterPredicate = (data: AssignableNode, filter: string): boolean => {
    let denFiltered = true;
    let typeFiltered = true;
    let stateFiltered = true;
    const filterValue = JSON.parse(filter);

    if (filterValue.den.length > 0) {
      denFiltered = matchesName(filterValue.den, data.den);
    }

    if (filterValue.types.length > 0) {
      typeFiltered = filterValue.types.indexOf(data.type) !== -1;
    }

    if (filterValue.states.length > 0) {
      stateFiltered = filterValue.states.indexOf(data.state) !== -1;
    }

    return denFiltered && typeFiltered && stateFiltered;
  }

  assign() {
    if (this.leftSelection.selected.length === 0 || this.selectedModuleElement === undefined) {
      return;
    }
    const items = this.shownSelection(this.leftSelection, this.leftDataSource);
    if (items.length === 0) {
      return;
    }
    const leftItems = this.leftDataSource.data;
    const rightItems = this.rightDataSource.data;

    this.isUpdating = true;
    this.moduleService.createAssign(this.moduleSetRelease, this.selectedModuleElement.moduleId, items)
      .pipe(finalize(() => {
        this.isUpdating = false;
      })).subscribe(_ => {
      this.snackBar.open('Assigned', '', {
        duration: 3000,
      });

      rightItems.push(...items);

      items.forEach(e => {
        const index = leftItems.indexOf(e);
        leftItems.splice(index, 1);
      });

      this.rightDataSource.data = [];
      this.rightDataSource.data = rightItems;
      this.leftDataSource.data = [];
      this.leftDataSource.data = leftItems;

      this.leftSelection.clear();
    });
  }

  unassign() {
    if (this.rightSelection.selected.length === 0) {
      return;
    }
    const rightItems = this.rightDataSource.data;
    const items = this.shownSelection(this.rightSelection, this.rightDataSource);
    if (items.length === 0) {
      return;
    }
    const leftItems = this.leftDataSource.data;

    this.isUpdating = true;
    this.moduleService.discardAssign(this.moduleSetRelease, this.selectedModuleElement.moduleId, items)
      .pipe(finalize(() => {
        this.isUpdating = false;
      })).subscribe(_ => {
      this.snackBar.open('Unassigned', '', {
        duration: 3000,
      });

      leftItems.push(...items);

      items.forEach(e => {
        const index = rightItems.indexOf(e);
        rightItems.splice(index, 1);
      });

      this.leftDataSource.data = [];
      this.leftDataSource.data = leftItems;
      this.rightDataSource.data = [];
      this.rightDataSource.data = rightItems;

      this.rightSelection.clear();
    });
  }

  hrefLink(item: AssignableNode): string[] {
    if (item.type === 'DT') {
      return ['/data_type', String(item.manifestId)];
    }
    return ['/core_component', item.type.toLowerCase(), String(item.manifestId)];
  }
}
