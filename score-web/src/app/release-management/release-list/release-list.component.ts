import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { SelectionModel } from '@angular/cdk/collections';
import { HttpParams } from '@angular/common/http';
import { MatDialog, MatDialogConfig } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router, RouterLink } from '@angular/router';
import { debounceTime, filter, finalize, map, takeUntil, tap } from 'rxjs/operators';
import { Message } from '@stomp/stompjs';
import { AuthService } from '../../authentication/auth.service';
import { messageTopicOf } from '../../basis/navbar/navbar.component';
import { RxStompService } from '../../common/score-rx-stomp';
import { ConfirmDialogService } from '../../common/confirm-dialog/confirm-dialog.service';
import { createTableColumns, defineTable, ScoreTableViewComponent } from '../../common/score-table';
import { selectionClearedOnNewSearch } from '../../common/score-table/selection-on-new-search';
import { LibrarySummary } from '../../library-management/domain/library';
import { LibraryChoice } from '../../library-management/domain/library-choice';
import { LibraryService } from '../../library-management/domain/library.service';
import { NamespaceService } from '../../namespace-management/domain/namespace.service';
import { ReleaseListEntry, WorkingRelease } from '../domain/release';
import { ReleaseService } from '../domain/release.service';
import { ReleaseDiagramDialogComponent } from '../release-diagram-dialog/release-diagram-dialog.component';
import { ReleasePackageLoadDialogComponent } from '../release-package-load-dialog/release-package-load-dialog.component';
import { CompactRecord, memoizeRow } from '../../common/record-compact-row';
import { ListPageComponent } from '../../common/list-page/list-page.component';
import { TitleWithLibrarySelector } from '../../common/title-with-library-selector/title-with-library-selector';
import { ResponsiveButtonComponent } from '../../common/responsive-button/responsive-button.component';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../common/score-table/score-table-view.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { MatIconButton } from '@angular/material/button';
import { MatMenuTrigger, MatMenu, MatMenuItem } from '@angular/material/menu';
import { MatIcon } from '@angular/material/icon';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../common/record-compact-row/record-compact-row.component';
import { DatePipe } from '@angular/common';

/** What the server announces to everyone of a release. */
interface ReleaseChange {
  libraryId: number;
  releaseId: number;
}

/** How long the list waits for more changes before it is loaded again. */
const RELOAD_DELAY_MS = 300;

const RELEASE_STATES = ['Initialized', 'Draft', 'Published'];

const RELEASE_TABLE = defineTable({
  storageKey: 'TableColumns-ReleasePage',
  columns: [
    { id: 'releaseNum', label: 'Release', width: 0, sortable: true },
    { id: 'state', label: 'State', width: 200, sortable: true },
    { id: 'creationTimestamp', label: 'Created On', header: 'Created on', width: 160, sortable: true },
    { id: 'lastUpdateTimestamp', label: 'Updated On', header: 'Updated on', width: 160, sortable: true },
  ],
  fixed: [{ id: 'more', position: 'end', width: 40 }],
  defaultSort: { active: 'lastUpdateTimestamp', direction: 'desc' },
  search: { key: 'releaseNum', placeholder: 'Search by Release' },
  filters: [
    { type: 'select', key: 'states', httpParam: 'releaseStates', label: 'State', options: RELEASE_STATES.map(e => ({ value: e, label: e })) },
    { type: 'updater', key: 'creatorLoginIdList', label: 'Creator' },
    { type: 'dateRange', key: 'createdDate', label: 'Created', httpParam: 'createdOn' },
    // The namespaces of the library: fetched, and many.
    { type: 'select', key: 'namespaces', httpParam: 'namespaceIds', label: 'Namespace', searchable: true },
    { type: 'updater', key: 'updaterLoginIdList', label: 'Updater' },
    { type: 'dateRange', key: 'updatedDate', label: 'Updated', httpParam: 'lastUpdatedOn' },
  ],
});

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [ListPageComponent, TitleWithLibrarySelector, ResponsiveButtonComponent, ScoreTableViewComponent_1, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, RouterLink, MatProgressSpinner, MatIconButton, MatMenuTrigger, MatIcon, ScoreCompactDefDirective, RecordCompactRowComponent, MatMenu, MatMenuItem, DatePipe],
  selector: 'score-release-list',
  templateUrl: './release-list.component.html'
})
export class ReleaseListComponent implements OnInit {
  private service = inject(ReleaseService);
  private libraryService = inject(LibraryService);
  private namespaceService = inject(NamespaceService);
  private snackBar = inject(MatSnackBar);
  private auth = inject(AuthService);
  private dialog = inject(MatDialog);
  private confirmDialogService = inject(ConfirmDialogService);
  private router = inject(Router);
  private stompService = inject(RxStompService);
  private destroyRef = inject(DestroyRef);

  title = 'Release';

  /** A release is being drafted, published or taken back to 'Initialized' (or was left being processed by an earlier version): it shows a spinner, and its detail is where it is recovered if it was left so. */
  isProcessing(state: string): boolean {
    return state === 'Processing' || state === 'Drafting' || state === 'Publishing' || state === 'Initializing';
  }

  readonly libraryChoice = new LibraryChoice(this.auth);

  /** What the compact row shows of a release: made once for a row. */
  readonly compactRecord = memoizeRow((release: ReleaseListEntry): CompactRecord => ({
    badges: [{text: release.state, kind: 'state', cssClass: 'release-state', colors: 'release',
      state: this.isProcessing(release.state) ? 'Processing' : release.state}],
    title: release.releaseNum,
    // also while it is being processed: a release that was left so is recovered in its detail
    link: '/release/' + release.releaseId,
    subtitle: release.guid,
    created: release.created ? { when: release.created.when, by: release.created.who?.loginId, label: 'Created' } : undefined,
    updated: release.lastUpdated ? { when: release.lastUpdated.when, by: release.lastUpdated.who?.loginId } : undefined
  }));

  readonly columns = createTableColumns(RELEASE_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<ReleaseListEntry>>(ScoreTableViewComponent);
  selection = new SelectionModel<number>(true, []);
  contextMenuItem: ReleaseListEntry;

  /** The list is of a library: it waits for the libraries, and loads again when another one is chosen. */
  readonly ready = signal(false);
  readonly extraParams = signal<Record<string, string>>({});
  readonly filterOptions = signal<Record<string, { value: string, label: string }[]>>({ namespaces: [] });
  /** While a release is being updated. */
  readonly busy = signal(false);

  private readonly clearSelectionOnNewSearch = selectionClearedOnNewSearch(this.selection);
  readonly load = (params: HttpParams) => {
    this.clearSelectionOnNewSearch(params);
    return this.service.getReleaseListPage(params).pipe(tap(page => this.deselectUnselectable(page.list)));
  };
  readonly rowKey = (row: ReleaseListEntry) => row.releaseId;
  readonly rowSelectable = (row: ReleaseListEntry) => this.isSelectable(row);

  get userToken() {
    return this.auth.getUserToken();
  }

  /** Loading a release package is for administrators: for no one else is the button there. */
  get isAdmin(): boolean {
    return this.auth.isAdmin();
  }

  /** The dialog loads a package in the background; a load that has succeeded changes the list, so it is loaded again when the load is over and when the dialog is closed. */
  loadReleasePackage() {
    const dialogRef = this.dialog.open(ReleasePackageLoadDialogComponent, {
      width: '720px',
      maxWidth: '95vw',
      maxHeight: '90vh',
      panelClass: 'score-centered-dialog-panel',
      autoFocus: false,
      disableClose: false
    });
    // The list behind the dialog is loaded again as soon as a load (or its undo) is over, not only when the dialog is closed.
    dialogRef.componentInstance.changed.pipe(takeUntil(dialogRef.afterClosed())).subscribe(() => this.view().reload());
    dialogRef.afterClosed().subscribe(() => this.view().reload());
  }

  ngOnInit() {
    this.watchReleaseChanges();
    this.watchFailuresOfMyReleases();
    this.libraryService.getLibrarySummaryList().subscribe(libraries => {
      this.libraryChoice.init(libraries);
      const libraryId = this.libraryChoice.library?.libraryId;
      if (!libraryId) {
        this.updateExtraParams();
        return;
      }
      this.namespaceService.getNamespaceSummaries(libraryId).subscribe(namespaces => {
        this.filterOptions.set({ namespaces: namespaces.map(e => ({ value: '' + e.namespaceId, label: e.uri })) });
        this.updateExtraParams();
        this.ready.set(true);
      });
    });
  }

  /**
   * A release of the library is created, discarded, or moved to another state, e.g. when a release that was
   * 'Processing' is a draft or published (or was given back after it failed): the list is loaded again, keeping the page,
   * the sort and the filters, without the user pressing the search button. The server announces it once the change is
   * committed. Changes in quick succession (a release and its components) are loaded once.
   */
  private watchReleaseChanges() {
    this.stompService.watch('/topic/release').pipe(
      map((message: Message) => JSON.parse(message.body) as ReleaseChange),
      filter(change => this.ready() && this.isOfChosenLibrary(change.libraryId)),
      debounceTime(RELOAD_DELAY_MS),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe(() => this.view().reload());
  }

  /**
   * The work for a release failed and the release was given back: the server tells the user who asked for it, on the topic
   * of their own account, and no one else. What went wrong is in the message sent to the user.
   */
  private watchFailuresOfMyReleases() {
    const username = this.auth.getUserToken()?.username;
    if (!username) {
      return;
    }
    this.stompService.watch(messageTopicOf(username)).pipe(
      map((message: Message) => JSON.parse(message.body)),
      filter(data => data.event === 'releaseFailed'),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe(() => {
      this.snackBar.open('A release could not be processed. See your messages for the details.', 'Messages', { duration: 10000 })
        .onAction().subscribe(() => this.router.navigateByUrl('/message'));
    });
  }

  /** A change that does not say which library it is of (0) is taken as of this one. */
  private isOfChosenLibrary(libraryId: number): boolean {
    return !libraryId || libraryId === this.libraryChoice.library?.libraryId;
  }

  private updateExtraParams() {
    this.extraParams.set({
      libraryId: '' + this.libraryChoice.library?.libraryId,
      excludeReleaseNums: WorkingRelease.releaseNum
    });
  }

  onLibraryChange(library?: LibrarySummary) {
    this.libraryChoice.choose(library);
    if (!library?.libraryId) {
      this.updateExtraParams();
      return;
    }
    // The namespaces of the previous library are not offered, and a chosen one is not sent with the new library.
    this.namespaceService.getNamespaceSummaries(library.libraryId).subscribe(namespaces => {
      this.view().setFilter('namespaces', []);
      this.filterOptions.set({ namespaces: namespaces.map(e => ({ value: '' + e.namespaceId, label: e.uri })) });
      this.updateExtraParams();
    });
  }

  /** A selected release that is no longer 'Initialized' (moved on by someone else) is not to be discarded: it leaves the selection. */
  private deselectUnselectable(rows: ReleaseListEntry[]) {
    this.selection.deselect(...rows.filter(row => !this.isSelectable(row)).map(row => row.releaseId));
  }

  isSelectable(row: ReleaseListEntry) {
    return (row.state === 'Initialized');
  }

  create() {
    if (!this.libraryChoice.library?.libraryId) {
      return;
    }
    this.router.navigateByUrl('/release/create');
  }

  createDraft(release: ReleaseListEntry) {
    this.router.navigateByUrl('release/' + release.releaseId + '/assign');
  }

  updateState(release: ReleaseListEntry, state: string) {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Update state to \'' + state + '\'?';
    dialogConfig.data.content = ['Are you sure you want to update the state to \'' + state + '\'?'];
    dialogConfig.data.action = 'Update';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.busy.set(true);
          this.service.updateState(release.releaseId, state)
            .pipe(finalize(() => {
              this.view().reload();
              this.busy.set(false);
            }))
            .subscribe(_ => {
              this.snackBar.open('Updated', '', {
                duration: 3000,
              });
            });
        }
      });
  }

  discard(release?: ReleaseListEntry) {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Discard Release?';
    if (release) {
      dialogConfig.data.content = ['Are you sure you want to discard the release \'' + release.releaseNum + '\'?'];
    } else if (this.selection.selected.length > 0) {
      dialogConfig.data.content = ['Are you sure you want to discard selected releases?'];
    } else {
      return;
    }
    dialogConfig.data.action = 'Discard';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          const releaseIds = (release) ? [release.releaseId, ] : [...this.selection.selected];
          this.service.discard(releaseIds).subscribe(_ => {
            this.snackBar.open('Discarded', '', {
              duration: 3000,
            });
            this.selection.deselect(...releaseIds);
            this.view().reload();
          });
        }
      });
  }

  showUmlDiagram(release: ReleaseListEntry, $event: MouseEvent) {
    if (!!$event) {
      $event.preventDefault();
      $event.stopPropagation();
    }
    const dialogConfig = new MatDialogConfig();
    dialogConfig.width = window.innerWidth + 'px';
    dialogConfig.height = '80vh';
    dialogConfig.data = { releaseId: release.releaseId };
    const dialogRef = this.dialog.open(ReleaseDiagramDialogComponent, dialogConfig);
    dialogRef.afterClosed().subscribe(_ => {
    });
  }
}
