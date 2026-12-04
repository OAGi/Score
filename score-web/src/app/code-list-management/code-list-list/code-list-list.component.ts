import { afterNextRender, ChangeDetectionStrategy, Component, inject, signal, viewChild } from '@angular/core';
import { SelectionModel } from '@angular/cdk/collections';
import { faLocationArrow } from '@fortawesome/free-solid-svg-icons';
import { HttpParams } from '@angular/common/http';
import { MatDialog, MatDialogConfig } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { forkJoin, of } from 'rxjs';
import { catchError, take } from 'rxjs/operators';
import { AccountList } from '../../account-management/domain/accounts';
import { AuthService } from '../../authentication/auth.service';
import { WebPageInfoService } from '../../basis/basis.service';
import { GithubIntegrationService, GithubStatus } from '../../cc-management/domain/github-integration.service';
import {
  StateChangeDialogComponent,
  StateChangeDialogResult,
  usesStateChangeDialog
} from '../../cc-management/state-change-dialog/state-change-dialog.component';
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
import { CodeListListEntry } from '../domain/code-list';
import { CODE_LIST_TABLE } from '../domain/code-list.table';
import { CodeListService } from '../domain/code-list.service';
import { memoizeRow } from '../../common/record-compact-row';
import { codeListCompactRecord } from '../domain/code-list-compact';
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
import { FaIconComponent } from '@fortawesome/angular-fontawesome';
import { ScoreDetailDefDirective } from '../../common/score-table/score-detail-def.directive';
import { MatCard, MatCardHeader, MatCardSubtitle, MatCardContent } from '@angular/material/card';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../common/record-compact-row/record-compact-row.component';
import { HighlightSearch, SeparatePipe } from '../../common/utility';
import { selectionClearedOnNewSearch } from '../../common/score-table/selection-on-new-search';

const WORKING_STATE_LIST = ['WIP', 'Draft', 'Candidate', 'ReleaseDraft', 'Published', 'Deleted'];
const RELEASE_STATE_LIST = ['WIP', 'QA', 'Production', 'Published', 'Deleted'];
const TRUE_FALSE = [{ value: 'true', label: 'True' }, { value: 'false', label: 'False' }];

const CODE_LIST_LIST_TABLE = defineTable({
  ...CODE_LIST_TABLE,
  filters: [
    { type: 'select', key: 'states', label: 'State' },
    { type: 'text', key: 'definition', label: 'Definition' },
    { type: 'text', key: 'module', label: 'Module' },
    { type: 'select', key: 'deprecated', label: 'Deprecated', options: TRUE_FALSE, onlyWhenOne: true },
    { type: 'select', key: 'newComponent', label: 'New', options: TRUE_FALSE, onlyWhenOne: true },
    ...CODE_LIST_TABLE.filters,
    // The namespaces of the library: fetched, and many.
    { type: 'select', key: 'namespaces', label: 'Namespace', searchable: true },
    // The branch is chosen beside the search box; it is part of the query.
    { type: 'text', key: 'releaseId', label: 'Branch', hidden: true },
  ],
});

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [ListPageComponent, TitleWithLibrarySelector, MatIconButton, MatTooltip, MatIcon, ScoreTableViewComponent_1, BranchSelectorComponent, MatDivider, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, NgStyle, RouterLink, FaIconComponent, ScoreDetailDefDirective, MatCard, MatCardHeader, MatCardSubtitle, MatCardContent, ScoreCompactDefDirective, RecordCompactRowComponent, DatePipe, HighlightSearch, SeparatePipe],
  selector: 'score-code-list-list',
  styleUrl: './code-list-list.component.css',
  templateUrl: './code-list-list.component.html'
})
export class CodeListListComponent {
  private service = inject(CodeListService);
  private releaseService = inject(ReleaseService);
  private libraryService = inject(LibraryService);
  private namespaceService = inject(NamespaceService);
  private auth = inject(AuthService);
  private dialog = inject(MatDialog);
  private confirmDialogService = inject(ConfirmDialogService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);
  private snackBar = inject(MatSnackBar);
  private githubService = inject(GithubIntegrationService);
  webPageInfo = inject(WebPageInfoService);

  faLocationArrow = faLocationArrow;
  title = 'Code List';
  readonly libraryChoice = new LibraryChoice(this.auth);
  readonly releaseChoice = new ReleaseChoice(this.auth);

  /** What the compact row shows of a code list: made once for a row. */
  readonly compactRecord = memoizeRow(codeListCompactRecord);

  readonly columns = createTableColumns(CODE_LIST_LIST_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<CodeListListEntry>>(ScoreTableViewComponent);
  readonly selection = new SelectionModel<CodeListListEntry>(true, [],
    true, (a, b) => a.codeListManifestId === b.codeListManifestId);

  /** The list is of a library and a branch: it waits for them, and loads again when another one is chosen. */
  readonly ready = signal(false);
  readonly extraParams = signal<Record<string, string>>({});
  readonly filterOptions = signal<Record<string, { value: string, label: string }[]>>({ states: [], namespaces: [] });
  /** While a code list is being created, or the state of the selected ones is being changed. */
  readonly busy = signal(false);

  private readonly clearSelectionOnNewSearch = selectionClearedOnNewSearch(this.selection);
  readonly load = (params: HttpParams) => {
    this.clearSelectionOnNewSearch(params);
    return this.service.getCodeListListPage(params);
  };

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

  createCodeList() {
    this.busy.set(true);
    this.service.create(this.releaseChoice.release?.releaseId)
      .subscribe(resp => {
        this.snackBar.open('Created', '', {
          duration: 3000,
        });
        this.router.navigateByUrl('/code_list/' + resp.codeListManifestId);
      }, _ => {
        this.busy.set(false);
      });
  }

  get showCreateCodeListBtn(): boolean {
    const userToken = this.auth.getUserToken();
    if (userToken.roles.includes('developer')) {
      if (!this.releaseChoice.release?.workingRelease) {
        return false;
      }
    } else {
      if (this.releaseChoice.release?.workingRelease) {
        return false;
      } else {
        return this.releaseChoice.release?.state === 'Published';
      }
    }
    return true;
  }

  /**
   * Whether an action of the toolbar applies to every selected code list: the same rules as the core components
   * (a state moves only for its owner, and Draft and Candidate only on the working branch, QA and Production only on a release).
   */
  canToolbarAction(action: string): boolean {
    const selected = this.selection.selected;
    if (selected.length === 0) {
      return false;
    }
    const owned = (e: CodeListListEntry) => e.owner.loginId === this.currentUser;
    switch (action) {
      case 'WIP':
        return selected.every(e => ['Draft', 'QA', 'Candidate'].includes(e.state) && owned(e));
      case 'Draft':
        return selected.every(e => e.state === 'WIP' && owned(e) && e.release.workingRelease);
      case 'QA':
        return selected.every(e => e.state === 'WIP' && owned(e) && !e.release.workingRelease);
      case 'Candidate':
        return selected.every(e => e.state === 'Draft' && owned(e) && e.release.workingRelease);
      case 'Production':
        return selected.every(e => e.state === 'QA' && owned(e) && !e.release.workingRelease);
      case 'Transfer':
        return selected.every(e => e.state === 'WIP' && owned(e));
      case 'Delete':
        return selected.every(e => e.state === 'WIP' && owned(e) && !this.hasRevision(e));
      case 'Restore':
      case 'Purge':
        return selected.every(e => e.state === 'Deleted');
      default:
        return false;
    }
  }

  /** Moves the selected code lists to a state, after the confirmation (and the GitHub status posts, when that integration is on). */
  multipleUpdateState(toState: string) {
    const selected = this.selection.selected;
    if (selected.length === 0) {
      return;
    }
    if (toState !== 'WIP' && selected.some(e => !e.namespaceId)) {
      this.snackBar.open('Namespace is required for all selected code lists before moving to Draft/QA.', '', {
        duration: 3000
      });
      return;
    }

    const header = 'Update state to \'' + toState + '\'?';
    const content = ['Are you sure you want to update the state to \'' + toState + '\'?'];
    if (toState === 'Production') {
      content.push('Once in the ' + toState + ' state it can no longer be changed or discarded.');
    }
    const action = (toState === 'Production') ? 'Update anyway' : 'Update';

    // Either way, the confirmation updates ALL selected code lists (issue #1533 for the GitHub dialog).
    this.githubService.getStatus()
      .pipe(take(1), catchError(() => of({ enabled: false, connected: false } as GithubStatus)))
      .subscribe(status => {
        const eligibleRows = selected.filter(e => usesStateChangeDialog(e.state, toState));
        if (status.enabled && eligibleRows.length > 0) {
          this.dialog.open(StateChangeDialogComponent, {
            data: {
              header, content, actionLabel: action, toState,
              targets: eligibleRows.map(e => ({
                ccType: 'code_list',
                manifestId: e.codeListManifestId,
                name: e.name,
                state: e.state
              }))
            },
            autoFocus: false
          }).afterClosed().subscribe((result: StateChangeDialogResult | undefined) => {
            if (result?.confirmed) {
              this.doUpdateState(toState, result.comments, result.fieldOptionOverrides);
            }
          });
        } else {
          const dialogConfig = this.confirmDialogService.newConfig();
          dialogConfig.data.header = header;
          dialogConfig.data.content = content;
          dialogConfig.data.action = action;
          this.confirmDialogService.open(dialogConfig).afterClosed().subscribe(result => {
            if (result) {
              this.doUpdateState(toState);
            }
          });
        }
      });
  }

  private doUpdateState(toState: string, comments?: { [key: string]: string },
                        projectFieldOptionOverrides?: { [key: string]: string }) {
    this.busy.set(true);
    this.service.updateStateOnList(this.selection.selected, toState, comments, projectFieldOptionOverrides)
      .subscribe(_ => {
        this.busy.set(false);
        this.snackBar.open('Updated', '', {
          duration: 3000
        });
        this.selectionClear();
        this.view().reload();
      }, err => {
        // The code lists before the failed one have moved: the list shows them as they are.
        this.busy.set(false);
        this.selectionClear();
        this.view().reload();
        throw err;
      });
  }

  openTransferDialogMultiple() {
    if (this.selection.selected.length === 0) {
      return;
    }

    const dialogConfig = new MatDialogConfig();
    dialogConfig.width = window.innerWidth + 'px';
    dialogConfig.data = { roles: this.auth.getUserToken().roles };
    const dialogRef = this.dialog.open(TransferOwnershipDialogComponent, dialogConfig);

    dialogRef.afterClosed().subscribe((result: AccountList) => {
      if (result) {
        this.service.transferOwnershipOnList(this.selection.selected, result.loginId).subscribe(_ => {
          this.snackBar.open('Transferred', '', {
            duration: 3000,
          });
          this.selectionClear();
          this.view().reload();
        });
      }
    });
  }

  openDialogCodeListListDelete() {
    const codeListIds = this.selection.selected.map(e => e.codeListManifestId);
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Delete Code ' + (codeListIds.length > 1 ? 'Lists' : 'List') + '?';
    dialogConfig.data.content = [
      'Are you sure you want to delete selected code ' + (codeListIds.length > 1 ? 'lists' : 'list') + '?'
    ];
    dialogConfig.data.action = 'Delete anyway';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.service.delete(...codeListIds).subscribe(_ => {
            this.snackBar.open('Deleted', '', {
              duration: 3000,
            });
            this.selectionClear();
            this.view().reload();
          });
        }
      });
  }

  openDialogCodeListListPurge() {
    const codeListIds = this.selection.selected.map(e => e.codeListManifestId);
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Purge Code ' + (codeListIds.length > 1 ? 'Lists' : 'List') + '?';
    dialogConfig.data.content = [
      'Are you sure you want to purge selected code ' + (codeListIds.length > 1 ? 'lists' : 'list') + '?'
    ];
    dialogConfig.data.action = 'Purge anyway';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.service.purge(...codeListIds).subscribe(_ => {
            this.snackBar.open('Purged', '', {
              duration: 3000,
            });
            this.selectionClear();
            this.view().reload();
          });
        }
      });
  }

  openDialogCodeListListRestore() {
    const codeListIds = this.selection.selected.map(e => e.codeListManifestId);
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Restore Code ' + (codeListIds.length > 1 ? 'Lists' : 'List') + '?';
    dialogConfig.data.content = [
      'Are you sure you want to restore selected code ' + (codeListIds.length > 1 ? 'lists' : 'list') + '?'
    ];
    dialogConfig.data.action = 'Restore';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.service.restore(...codeListIds).subscribe(_ => {
            this.snackBar.open('Restored', '', {
              duration: 3000,
            });
            this.selectionClear();
            this.view().reload();
          });
        }
      });
  }

  hasRevision(item: CodeListListEntry): boolean {
    if (!item) {
      return false;
    }
    return item.log.revisionNum > 1;
  }

  isEditable(item: CodeListListEntry) {
    if (!item) {
      return false;
    }
    return item.access === 'CanEdit';
  }

  openTransferDialog(item: CodeListListEntry, event?: MouseEvent) {
    if (!this.isEditable(item)) {
      return;
    }

    const dialogConfig = new MatDialogConfig();
    dialogConfig.width = window.innerWidth + 'px';
    dialogConfig.data = { roles: this.auth.getUserToken().roles };
    const dialogRef = this.dialog.open(TransferOwnershipDialogComponent, dialogConfig);

    dialogRef.afterClosed().subscribe((result: AccountList) => {
      if (result) {
        this.service.transferOwnership(item.codeListManifestId, result.loginId).subscribe(_ => {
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
