import { afterNextRender, ChangeDetectionStrategy, Component, inject, signal, viewChild } from '@angular/core';
import { SelectionModel } from '@angular/cdk/collections';
import { HttpParams } from '@angular/common/http';
import { MatDialog, MatDialogConfig } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, Router } from '@angular/router';
import { forkJoin } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { AccountList } from '../../account-management/domain/accounts';
import { AuthService } from '../../authentication/auth.service';
import { WebPageInfoService } from '../../basis/basis.service';
import { ConfirmDialogService } from '../../common/confirm-dialog/confirm-dialog.service';
import { createTableColumns, defineTable, ScoreTableViewComponent } from '../../common/score-table';
import { TransferOwnershipDialogComponent } from '../../common/transfer-ownership-dialog/transfer-ownership-dialog.component';
import { LibrarySummary } from '../../library-management/domain/library';
import { LibraryChoice } from '../../library-management/domain/library-choice';
import { LibraryService } from '../../library-management/domain/library.service';
import { NamespaceSummary } from '../../namespace-management/domain/namespace';
import { NamespaceService } from '../../namespace-management/domain/namespace.service';
import { ReleaseSummary } from '../../release-management/domain/release';
import { ReleaseChoice } from '../../release-management/domain/release-choice';
import { ReleaseService } from '../../release-management/domain/release.service';
import { AgencyIdListListEntry } from '../domain/agency-id-list';
import { AgencyIdListService } from '../domain/agency-id-list.service';
import { CompactRecord, memoizeRow } from '../../common/record-compact-row';
import { SeparatePipe, HighlightSearch } from '../../common/utility';
import { ListPageComponent } from '../../common/list-page/list-page.component';
import { TitleWithLibrarySelector } from '../../common/title-with-library-selector/title-with-library-selector';
import { MatIconButton } from '@angular/material/button';
import { MatTooltip } from '@angular/material/tooltip';
import { MatIcon } from '@angular/material/icon';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../common/score-table/score-table-view.component';
import { BranchSelectorComponent } from '../../common/branch-selector/branch-selector.component';
import { MatDivider } from '@angular/material/list';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { NgStyle, DatePipe } from '@angular/common';
import { ScoreDetailDefDirective } from '../../common/score-table/score-detail-def.directive';
import { MatCard, MatCardContent } from '@angular/material/card';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../common/record-compact-row/record-compact-row.component';
import { selectionClearedOnNewSearch } from '../../common/score-table/selection-on-new-search';

const WORKING_STATE_LIST = ['WIP', 'Draft', 'Candidate', 'ReleaseDraft', 'Published', 'Deleted'];
const RELEASE_STATE_LIST = ['WIP', 'QA', 'Production', 'Published', 'Deleted'];
const TRUE_FALSE = [{ value: 'true', label: 'True' }, { value: 'false', label: 'False' }];

const AGENCY_ID_LIST_TABLE = defineTable({
  storageKey: 'TableColumns-AgencyIdListPage',
  columns: [
    { id: 'state', label: 'State', width: 104, sortable: true },
    { id: 'name', label: 'Name', width: 0, sortable: true },
    { id: 'versionId', label: 'Version', width: 100, sortable: true },
    { id: 'revision', label: 'Revision', width: 100, sortable: true },
    { id: 'owner', label: 'Owner', width: 140, sortable: true },
    { id: 'module', label: 'Module', width: 400, sortable: true },
    { id: 'lastUpdateTimestamp', label: 'Updated On', header: 'Updated on', width: 160, sortable: true },
  ],
  defaultSort: { active: 'lastUpdateTimestamp', direction: 'desc' },
  search: { key: 'name', placeholder: 'Search by Name' },
  filters: [
    { type: 'select', key: 'states', label: 'State' },
    { type: 'text', key: 'definition', label: 'Definition' },
    { type: 'text', key: 'module', label: 'Module' },
    { type: 'select', key: 'deprecated', label: 'Deprecated', options: TRUE_FALSE, onlyWhenOne: true },
    { type: 'select', key: 'newComponent', label: 'New', options: TRUE_FALSE, onlyWhenOne: true },
    { type: 'updater', key: 'ownerLoginIdList', label: 'Owner' },
    { type: 'updater', key: 'updaterLoginIdList', label: 'Updater' },
    { type: 'dateRange', key: 'updatedDate', label: 'Updated', httpParam: 'lastUpdatedOn' },
    // The namespaces of the library: fetched, and many.
    { type: 'select', key: 'namespaces', label: 'Namespace', searchable: true },
    // The branch is chosen beside the search box; it is part of the query.
    { type: 'text', key: 'releaseId', label: 'Branch', hidden: true },
  ],
});

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [ListPageComponent, TitleWithLibrarySelector, MatIconButton, MatTooltip, MatIcon, ScoreTableViewComponent_1, BranchSelectorComponent, MatDivider, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, NgStyle, ScoreDetailDefDirective, MatCard, MatCardContent, ScoreCompactDefDirective, RecordCompactRowComponent, DatePipe, HighlightSearch, SeparatePipe],
  selector: 'score-agency-id-list-list',
  styleUrl: './agency-id-list-list.component.css',
  templateUrl: './agency-id-list-list.component.html'
})
export class AgencyIdListListComponent {
  private service = inject(AgencyIdListService);
  private releaseService = inject(ReleaseService);
  private libraryService = inject(LibraryService);
  private namespaceService = inject(NamespaceService);
  private auth = inject(AuthService);
  private dialog = inject(MatDialog);
  private confirmDialogService = inject(ConfirmDialogService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);
  private snackBar = inject(MatSnackBar);
  webPageInfo = inject(WebPageInfoService);

  title = 'Agency ID List';
  canSelect = ['WIP', 'Deleted'];
  readonly libraryChoice = new LibraryChoice(this.auth);
  readonly releaseChoice = new ReleaseChoice(this.auth);

  /** What the compact row shows of an agency ID list: made once for a row. */
  readonly compactRecord = memoizeRow((entry: AgencyIdListListEntry): CompactRecord => ({
    badges: [
      { text: new SeparatePipe().transform(entry.state), kind: 'state', cssClass: 'cl-state', state: entry.state },
      ...(entry.deprecated ? [{ text: 'Deprecated', kind: 'state' as const, cssClass: 'cl-state', state: 'Deprecated' }] : [])
    ],
    isNew: entry.newComponent,
    title: entry.name,
    link: '/agency_id_list/' + entry.agencyIdListManifestId,
    subtitle: entry.guid,
    meta: [
      { label: 'Rev.', value: '' + entry.log?.revisionNum },
      { label: 'Owner', value: entry.owner?.loginId, strong: true },
      ...(entry.versionId ? [{ label: 'Version', value: entry.versionId, priority: 1 as const }] : []),
      ...(entry.module ? [{ label: 'Module', value: entry.module, priority: 4 as const }] : [])
    ],
    updated: entry.lastUpdated ? { when: entry.lastUpdated.when, by: entry.lastUpdated.who?.loginId } : undefined
  }));

  readonly columns = createTableColumns(AGENCY_ID_LIST_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<AgencyIdListListEntry>>(ScoreTableViewComponent);
  readonly selection = new SelectionModel<AgencyIdListListEntry>(true, [],
    true, (a, b) => a.agencyIdListManifestId === b.agencyIdListManifestId);

  /** The list is of a library and a branch: it waits for them, and loads again when another one is chosen. */
  readonly ready = signal(false);
  readonly extraParams = signal<Record<string, string>>({});
  readonly filterOptions = signal<Record<string, { value: string, label: string }[]>>({ states: [], namespaces: [] });
  /** While an item is being deleted. */
  readonly busy = signal(false);

  /**
   * Whether the branch has an Agency ID List that is not deleted. It is asked of the server, not told by the rows of the page, which a
   * filter or another page leaves out. It is taken as true until it is known, so that the button does not show for a moment.
   */
  readonly branchHasAgencyIdList = signal(true);

  private readonly clearSelectionOnNewSearch = selectionClearedOnNewSearch(this.selection);
  /** Every load of the page (a search, a delete, a purge, a restore) asks again whether the branch has a list. */
  readonly load = (params: HttpParams) => {
    this.clearSelectionOnNewSearch(params);
    this.refreshBranchHasAgencyIdList();
    return this.service.getAgencyIdListListPage(params);
  };
  readonly rowSelectable = (row: AgencyIdListListEntry) =>
    this.canSelect.indexOf(row.state) > -1 && !this.hasRevision(row) && row.owner.loginId === this.currentUser;

  constructor() {
    afterNextRender(() => this.start());
  }

  /** Once the table view has the query of the URL: the library and the branch that it asks for, and the choices of the filters. */
  private start() {
    const requestedReleaseId = Number(this.view().filterValue('releaseId') || 0);
    this.libraryService.getLibrarySummaryList().subscribe(libraries => {
      this.libraryChoice.init(libraries);
      const libraryId = this.libraryChoice.library?.libraryId;
      forkJoin([
        this.releaseService.getReleaseSummaryList(libraryId, ['Draft', 'Published']),
        this.namespaceService.getNamespaceSummaries(libraryId)
      ]).subscribe(([releases, namespaces]) => {
        this.releaseChoice.init(releases, requestedReleaseId);
        this.filterOptions.update(options => ({ ...options, namespaces: namespaces.map(e => ({ value: '' + e.namespaceId, label: e.uri })) }));
        this.applyChoices();
        this.ready.set(true);
      });
    });
  }

  private refreshBranchHasAgencyIdList() {
    const release = this.releaseChoice.release;
    if (!release?.workingRelease || !this.auth.getUserToken()?.roles.includes('developer')) {
      return;
    }
    this.service.hasActiveAgencyIdList(release.releaseId)
      .subscribe(exists => this.branchHasAgencyIdList.set(exists));
  }

  /** The library and the branch go to the query. */
  private applyChoices() {
    this.view().setFilter('releaseId', '' + (this.releaseChoice.release?.releaseId || 0));
    this.extraParams.set({ libraryId: '' + this.libraryChoice.library?.libraryId });
    const states = this.releaseChoice.release?.workingRelease ? WORKING_STATE_LIST : RELEASE_STATE_LIST;
    // A state that the branch does not offer does not stay in the query, where no field would show it.
    const selected = (this.view().filterValue('states') || []) as string[];
    this.view().setFilter('states', selected.filter(e => states.includes(e)));
    this.filterOptions.update(options => ({ ...options, states: states.map(e => ({ value: e, label: e })) }));
  }

  onBranchChange(release: ReleaseSummary) {
    this.releaseChoice.choose(release);
    this.applyChoices();
    this.view().onSearch();
  }

  /** The namespaces of the library go to the filter; a namespace chosen for another library does not stay in the query. */
  private applyNamespaces(namespaces: NamespaceSummary[]) {
    this.view().setFilter('namespaces', []);
    this.filterOptions.update(options => ({ ...options, namespaces: namespaces.map(e => ({ value: '' + e.namespaceId, label: e.uri })) }));
  }

  onLibraryChange(library: LibrarySummary) {
    this.libraryChoice.choose(library);
    forkJoin([
      this.releaseService.getReleaseSummaryList(library.libraryId, ['Draft', 'Published']),
      this.namespaceService.getNamespaceSummaries(library.libraryId)
    ]).subscribe(([releases, namespaces]) => {
      this.releaseChoice.init(releases);
      this.applyNamespaces(namespaces);
      this.applyChoices();
      this.view().onSearch();
    });
  }

  selectionClear() {
    this.selection.clear();
  }

  get currentUser(): string {
    const userToken = this.auth.getUserToken();
    return (userToken) ? userToken.username : undefined;
  }

  createAgencyIdList() {
    this.service.create(this.releaseChoice.release?.releaseId)
      .subscribe(resp => {
        this.snackBar.open('Created', '', {
          duration: 3000,
        });
        this.router.navigateByUrl('/agency_id_list/' + resp.agencyIdListManifestId);
      });
  }

  get showCreateAgencyIdListBtn(): boolean {
    const userToken = this.auth.getUserToken();
    if (userToken.roles.includes('developer')) {
      if (!this.releaseChoice.release?.workingRelease) {
        return false;
      }
      return !this.branchHasAgencyIdList();
    } else {
      if (this.releaseChoice.release?.workingRelease) {
        return false;
      } else {
        return this.releaseChoice.release?.state === 'Published';
      }
    }
  }

  get showDeleteBtn(): boolean {
    return this.selection.selected.length > 0 ?
      this.selection.selected.filter(e => e.state === 'Deleted').length === 0 :
      false;
  }

  get showRestoreBtn(): boolean {
    return this.selection.selected.length > 0 ?
      this.selection.selected.filter(e => e.state === 'WIP').length === 0 :
      false;
  }

  openDialogAgencyIdListListDelete() {
    const agencyIdListIds = this.selection.selected.map(e => e.agencyIdListManifestId);
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Delete Agency Id ' + (agencyIdListIds.length > 1 ? 'Lists' : 'List') + '?';
    dialogConfig.data.content = [
      'Are you sure you want to delete selected agency id ' + (agencyIdListIds.length > 1 ? 'lists' : 'list') + '?'
    ];
    dialogConfig.data.action = 'Delete anyway';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.service.delete(...agencyIdListIds).subscribe(_ => {
            this.snackBar.open('Deleted', '', {
              duration: 3000,
            });
            this.selectionClear();
            this.view().reload();
          });
        }
      });
  }

  openDialogAgencyIdListListPurge() {
    const agencyIdListIds = this.selection.selected.map(e => e.agencyIdListManifestId);
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Purge Agency Id ' + (agencyIdListIds.length > 1 ? 'Lists' : 'List') + '?';
    dialogConfig.data.content = [
      'Are you sure you want to purge selected agency id ' + (agencyIdListIds.length > 1 ? 'lists' : 'list') + '?'
    ];
    dialogConfig.data.action = 'Purge anyway';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.service.purge(...agencyIdListIds).subscribe(_ => {
            this.snackBar.open('Purged', '', {
              duration: 3000,
            });
            this.selectionClear();
            this.view().reload();
          });
        }
      });
  }

  openDialogAgencyIdListListRestore() {
    const agencyIdListIds = this.selection.selected.map(e => e.agencyIdListManifestId);
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Restore Agency Id ' + (agencyIdListIds.length > 1 ? 'Lists' : 'List') + '?';
    dialogConfig.data.content = [
      'Are you sure you want to restore selected agency Id ' + (agencyIdListIds.length > 1 ? 'lists' : 'list') + '?'
    ];
    dialogConfig.data.action = 'Restore';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.service.restore(...agencyIdListIds).subscribe(_ => {
            this.snackBar.open('Restored', '', {
              duration: 3000,
            });
            this.selectionClear();
            this.view().reload();
          });
        }
      });
  }

  hasRevision(item: AgencyIdListListEntry): boolean {
    if (!item) {
      return false;
    }
    return item.log.revisionNum > 1;
  }

  isEditable(item: AgencyIdListListEntry) {
    if (!item) {
      return false;
    }
    return item.owner.loginId === this.currentUser && item.state === 'WIP';
  }

  openTransferDialog(item: AgencyIdListListEntry, event?: MouseEvent) {
    if (!this.isEditable(item)) {
      return;
    }

    const dialogConfig = new MatDialogConfig();
    dialogConfig.width = window.innerWidth + 'px';
    dialogConfig.data = { roles: this.auth.getUserToken().roles };
    const dialogRef = this.dialog.open(TransferOwnershipDialogComponent, dialogConfig);

    dialogRef.afterClosed().subscribe((result: AccountList) => {
      if (result) {
        this.service.transferOwnership(item.agencyIdListManifestId, result.loginId).subscribe(_ => {
          this.snackBar.open('Transferred', '', {
            duration: 3000,
          });
          this.selection.clear();
          this.view().reload();
        });
      }
    });
  }
}
