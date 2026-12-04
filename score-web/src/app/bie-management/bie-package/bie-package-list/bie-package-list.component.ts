import { afterNextRender, ChangeDetectionStrategy, Component, inject, signal, viewChild } from '@angular/core';
import { canReceiveOwnership, transferDialogRoles } from '../../../common/ownership-transfer';
import { ROLE } from '../../../authentication/domain/role';
import { HttpParams } from '@angular/common/http';
import { SelectionModel } from '@angular/cdk/collections';
import { MatDialog, MatDialogConfig } from '@angular/material/dialog';
import { Router, RouterLink } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { AccountListService } from '../../../account-management/domain/account-list.service';
import { ConfirmDialogService } from '../../../common/confirm-dialog/confirm-dialog.service';
import { BiePackage, BiePackageListEntry } from '../domain/bie-package';
import { BiePackageService } from '../domain/bie-package.service';
import { WebPageInfoService } from '../../../basis/basis.service';
import { ReleaseSummary } from '../../../release-management/domain/release';
import { ReleaseService } from '../../../release-management/domain/release.service';
import { AuthService } from '../../../authentication/auth.service';
import { UserToken } from '../../../authentication/domain/auth';
import { MailService } from '../../../common/score-mail.service';
import { TransferOwnershipDialogComponent } from '../../../common/transfer-ownership-dialog/transfer-ownership-dialog.component';
import { AccountList } from '../../../account-management/domain/accounts';
import { createTableColumns, defineTable, ScoreTableViewComponent } from '../../../common/score-table';
import { LibraryService } from '../../../library-management/domain/library.service';
import { LibrarySummary } from '../../../library-management/domain/library';
import { LibraryChoice } from '../../../library-management/domain/library-choice';
import { CompactRecord, memoizeRow } from '../../../common/record-compact-row';
import { ListPageComponent } from '../../../common/list-page/list-page.component';
import { TitleWithLibrarySelector } from '../../../common/title-with-library-selector/title-with-library-selector';
import { ResponsiveButtonComponent } from '../../../common/responsive-button/responsive-button.component';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../../common/score-table/score-table-view.component';
import { BranchSelectorComponent } from '../../../common/branch-selector/branch-selector.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../../common/score-table/score-column-def.directive';
import { NgStyle, DatePipe } from '@angular/common';
import { MatTooltip } from '@angular/material/tooltip';
import { MatIcon } from '@angular/material/icon';
import { ScoreCompactDefDirective } from '../../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../../common/record-compact-row/record-compact-row.component';
import { HighlightSearch, JoinPipe } from '../../../common/utility';
import { selectionClearedOnNewSearch } from '../../../common/score-table/selection-on-new-search';

const BIE_PACKAGE_TABLE = defineTable({
  storageKey: 'TableColumns-BiePackagePage',
  columns: [
    { id: 'state', label: 'State', width: 104, sortable: true },
    { id: 'branch', label: 'Branch', width: 100, sortable: true },
    { id: 'name', label: 'Package Name', width: 0, sortable: true },
    { id: 'versionId', label: 'Version ID', width: 160, sortable: true },
    { id: 'versionName', label: 'Version Name', width: 160, sortable: true },
    { id: 'owner', label: 'Owner', width: 140, sortable: true },
    { id: 'description', label: 'Description', width: 400, sortable: true },
    { id: 'lastUpdateTimestamp', label: 'Updated On', header: 'Updated on', sortLabel: 'Last Update Timestamp', width: 160, sortable: true },
  ],
  defaultSort: [{ active: 'lastUpdateTimestamp', direction: 'desc' }],
  search: { key: 'name', placeholder: 'Search by Package Name' },
  filters: [
    { type: 'select', key: 'states', label: 'State', options: ['WIP', 'QA', 'Production'].map(e => ({ value: e, label: e })) },
    { type: 'text', key: 'versionId', label: 'Version ID' },
    { type: 'text', key: 'versionName', label: 'Version Name' },
    { type: 'text', key: 'description', label: 'Package Description' },
    { type: 'updater', key: 'ownerLoginIdList', label: 'Owner' },
    { type: 'updater', key: 'updaterLoginIdList', label: 'Updater' },
    { type: 'dateRange', key: 'updatedDate', label: 'Updated', httpParam: 'lastUpdatedOn' },
    { type: 'text', key: 'businessContext', label: 'BIE Business Context' },
    { type: 'text', key: 'version', label: 'BIE Version' },
    { type: 'text', key: 'remark', label: 'BIE Remark' },
    // The branches are chosen beside the search box; they are part of the query.
    { type: 'select', key: 'releaseIds', label: 'Branch', hidden: true },
    // In the URL, with no field to edit it.
    { type: 'text', key: 'den', label: 'DEN', hidden: true },
  ],
});

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [ListPageComponent, TitleWithLibrarySelector, ResponsiveButtonComponent, ScoreTableViewComponent_1, BranchSelectorComponent, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, NgStyle, RouterLink, MatTooltip, MatIcon, ScoreCompactDefDirective, RecordCompactRowComponent, DatePipe, HighlightSearch, JoinPipe],
  selector: 'score-bie-package-list',
  styleUrl: './bie-package-list.component.css',
  templateUrl: './bie-package-list.component.html'
})
export class BiePackageListComponent {
  private biePackageService = inject(BiePackageService);
  private mailService = inject(MailService);
  private accountService = inject(AccountListService);
  private releaseService = inject(ReleaseService);
  private libraryService = inject(LibraryService);
  private auth = inject(AuthService);
  private dialog = inject(MatDialog);
  private confirmDialogService = inject(ConfirmDialogService);
  private router = inject(Router);
  private snackBar = inject(MatSnackBar);
  webPageInfo = inject(WebPageInfoService);

  title = 'BIE Package';

  readonly libraryChoice = new LibraryChoice(this.auth);
  /** What the compact row shows of a BIE package: made once for a row. */
  readonly compactRecord = memoizeRow((biePackage: BiePackageListEntry): CompactRecord => ({
    badges: [
      { text: biePackage.state, kind: 'state', cssClass: 'bie-state', state: biePackage.state },
      ...(biePackage.releases?.length ? [{ text: biePackage.releases.map(release => release.releaseNum).join(', ') }] : [])
    ],
    title: biePackage.name,
    link: '/bie_package/' + biePackage.biePackageId,
    meta: [
      { label: 'Owner', value: biePackage.owner?.loginId, strong: true },
      ...(biePackage.versionId ? [{ label: 'Version ID', value: biePackage.versionId, priority: 1 as const }] : []),
      ...(biePackage.versionName ? [{ label: 'Version Name', value: biePackage.versionName, priority: 1 as const }] : []),
      ...(biePackage.description ? [{ label: 'Description', value: biePackage.description, priority: 3 as const }] : [])
    ],
    updated: biePackage.lastUpdated ? { when: biePackage.lastUpdated.when, by: biePackage.lastUpdated.who?.loginId } : undefined
  }));

  readonly columns = createTableColumns(BIE_PACKAGE_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<BiePackageListEntry>>(ScoreTableViewComponent);
  readonly selection = new SelectionModel<number>(true, []);

  /** The list is of a library: it waits for it, and loads again when another one is chosen. */
  readonly ready = signal(false);
  readonly extraParams = signal<Record<string, string>>({});
  /** While an action is in progress. */
  readonly busy = signal(false);

  /** The branches of the library that the packages can be of, and those chosen. */
  releases: ReleaseSummary[] = [];
  selectedReleases: ReleaseSummary[] = [];

  private readonly clearSelectionOnNewSearch = selectionClearedOnNewSearch(this.selection);
  readonly load = (params: HttpParams) => {
    this.clearSelectionOnNewSearch(params);
    return this.biePackageService.getBiePackageListPage(params);
  };
  readonly rowKey = (row: BiePackageListEntry) => row.biePackageId;

  constructor() {
    afterNextRender(() => this.start());
  }

  /** Once the table view has the query of the URL: the library that it works for, and the branches that it asks for. */
  private start() {
    this.libraryService.getLibrarySummaryList().subscribe(libraries => {
      this.libraryChoice.init(libraries);
      this.applyLibrary();
      this.releaseService.getReleaseSummaryList(this.libraryChoice.library?.libraryId, ['Published']).subscribe(releases => {
        this.initReleases(releases);
        this.ready.set(true);
      });
    });
  }

  private applyLibrary() {
    this.extraParams.set({ libraryId: '' + this.libraryChoice.library?.libraryId });
  }

  /** The branches that the URL asks for are among those of the library. */
  private initReleases(releases: ReleaseSummary[]) {
    this.releases = releases.filter(e => !e.workingRelease);
    const requested = (this.view().filterValue('releaseIds') as string[] | undefined) ?? [];
    this.selectedReleases = requested.map(id => this.releases.find(r => '' + r.releaseId === id)).filter(e => !!e);
    this.applyReleases();
  }

  /** The branches that are chosen go to the query: searching is the user's (or the library's change's) call. */
  applyReleases() {
    this.view().setFilter('releaseIds', this.selectedReleases.map(e => '' + e.releaseId));
  }

  onLibraryChange(library: LibrarySummary) {
    this.libraryChoice.choose(library);
    this.releaseService.getReleaseSummaryList(library.libraryId, ['Published']).subscribe(releases => {
      this.initReleases(releases);
      // A change of the library's parameter searches by itself.
      this.applyLibrary();
    });
  }

  get userToken(): UserToken {
    return this.auth.getUserToken();
  }

  get isAdmin(): boolean {
    return this.auth.isAdmin();
  }

  releaseNums(elm: BiePackage): string[] {
    return (!!elm.releases && elm.releases.length > 0) ? elm.releases.map(e => e.releaseNum) : [];
  }

  isEditable(element: BiePackageListEntry): boolean {
    if (!element) {
      return false;
    }
    return element.access === 'CanEdit';
  }

  /**
   * Asking needs Email-Based Workflows. The server refuses a request for a BIE Package that the user owns already and for one that is
   * not in the 'WIP' state, as only such a BIE Package can be transferred. The list offers it only for one that the owner could
   * transfer to the user in the Transfer Ownership dialog (a developer's goes to developers, an end-user's to end-users).
   */
  isOwnershipTransferRequestable(element: BiePackageListEntry): boolean {
    const userToken = this.auth.getUserToken();
    return !!element && !!userToken?.functionsRequiringEmailTransmission?.enabled
      && element.owner.loginId !== userToken.username && element.state === 'WIP'
      && canReceiveOwnership('kind-of-owner', element.owner, userToken);
  }

  requestOwnershipTransfer(biePackage: BiePackageListEntry, $event?) {
    if (!!$event) {
      $event.preventDefault();
      $event.stopPropagation();
    }

    this.busy.set(true);
    this.mailService.requestBiePackageOwnershipTransfer(biePackage.biePackageId).subscribe(_ => {
      this.busy.set(false);
      this.snackBar.open('Request Sent', '', {
        duration: 3000,
      });
    }, error => {
      this.busy.set(false);
    });
  }

  create() {
    this.biePackageService.create(this.libraryChoice.library?.libraryId).subscribe(biePackageId => {
      this.snackBar.open('Created', '', {
        duration: 3000,
      });

      this.router.navigateByUrl('/bie_package/' + biePackageId);
    });
  }

  discard(biePackage?: BiePackageListEntry) {
    const biePackageIds = (!!biePackage) ? [biePackage.biePackageId,] : this.selection.selected;
    this.openDialogBiePackageDiscard(biePackageIds);
  }

  openDialogBiePackageDiscard(biePackageIds: number[]) {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Discard BIE Package' + (biePackageIds.length > 1 ? 's' : '') + '?';
    dialogConfig.data.content = [
      'Are you sure you want to discard selected BIE package' + (biePackageIds.length > 1 ? 's' : '') + '?',
      'The BIE package' + (biePackageIds.length > 1 ? 's' : '') + ' will be permanently removed.'
    ];
    dialogConfig.data.action = 'Discard';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.biePackageService.delete(...biePackageIds).subscribe(_ => {
            this.snackBar.open('Discarded', '', {
              duration: 3000,
            });
            this.selection.clear();
            this.view().reload();
          });
        }
      });
  }

  openTransferDialog(biePackage: BiePackageListEntry, $event?) {
    if (!!$event) {
      $event.preventDefault();
      $event.stopPropagation();
    }

    if (!this.isEditable(biePackage) && !this.isAdmin) {
      return;
    }

    this.accountService.getAccount(biePackage.owner.userId).subscribe(resp => {
      const dialogConfig = new MatDialogConfig();
      dialogConfig.width = window.innerWidth + 'px';
      dialogConfig.data = { roles: transferDialogRoles('kind-of-owner', { roles: resp.developer ? [ROLE.DEVELOPER] : [] }) };
      const dialogRef = this.dialog.open(TransferOwnershipDialogComponent, dialogConfig);

      dialogRef.afterClosed().subscribe((result: AccountList) => {
        if (result) {
          this.busy.set(true);
          this.biePackageService.transferOwnership(biePackage.biePackageId, result.loginId).subscribe(_ => {
            this.snackBar.open('Transferred', '', {
              duration: 3000,
            });
            this.selection.clear();
            this.view().reload();
            this.busy.set(false);
          }, error => {
            this.busy.set(false);
            throw error;
          });
        }
      });
    });
  }
}
