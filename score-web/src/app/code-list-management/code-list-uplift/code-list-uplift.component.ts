import { afterNextRender, ChangeDetectionStrategy, Component, inject, signal, viewChild } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { SelectionModel } from '@angular/cdk/collections';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router, RouterLink } from '@angular/router';
import { faLocationArrow } from '@fortawesome/free-solid-svg-icons';
import { ReplaySubject } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { CodeListListEntry } from '../domain/code-list';
import { CodeListService } from '../domain/code-list.service';
import { CODE_LIST_TABLE } from '../domain/code-list.table';
import { initFilter, loadBranch, saveBranch, HighlightSearch, SeparatePipe } from '../../common/utility';
import { ReleaseSummary } from '../../release-management/domain/release';
import { ReleaseService } from '../../release-management/domain/release.service';
import { AuthService } from '../../authentication/auth.service';
import { ConfirmDialogService } from '../../common/confirm-dialog/confirm-dialog.service';
import { WebPageInfoService } from '../../basis/basis.service';
import { createTableColumns, defineTable, ScoreTableViewComponent } from '../../common/score-table';
import { LibrarySummary } from '../../library-management/domain/library';
import { LibraryChoice } from '../../library-management/domain/library-choice';
import { LibraryService } from '../../library-management/domain/library.service';
import { memoizeRow } from '../../common/record-compact-row';
import { codeListCompactRecord } from '../domain/code-list-compact';
import { ListPageComponent } from '../../common/list-page/list-page.component';
import { TitleWithLibrarySelector } from '../../common/title-with-library-selector/title-with-library-selector';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../common/score-table/score-table-view.component';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatSelect, MatSelectTrigger } from '@angular/material/select';
import { MatOption } from '@angular/material/autocomplete';
import { MatSelectSearchComponent } from 'ngx-mat-select-search';
import { MatIcon } from '@angular/material/icon';
import { MatDivider } from '@angular/material/list';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { NgStyle, AsyncPipe, DatePipe } from '@angular/common';
import { MatTooltip } from '@angular/material/tooltip';
import { FaIconComponent } from '@fortawesome/angular-fontawesome';
import { ScoreDetailDefDirective } from '../../common/score-table/score-detail-def.directive';
import { MatCard, MatCardHeader, MatCardSubtitle, MatCardContent } from '@angular/material/card';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../common/record-compact-row/record-compact-row.component';
import { MatButton } from '@angular/material/button';
import { selectionClearedOnLoad } from '../../common/score-table/selection-cleared-on-load';

const RELEASE_STATE_LIST = ['WIP', 'QA', 'Production', 'Published', 'Deleted'];
const TRUE_FALSE = [{ value: 'true', label: 'True' }, { value: 'false', label: 'False' }];

const CODE_LIST_UPLIFT_TABLE = defineTable({
  ...CODE_LIST_TABLE,
  filters: [
    { type: 'select', key: 'states', label: 'State', options: RELEASE_STATE_LIST.map(e => ({ value: e, label: e })) },
    { type: 'text', key: 'definition', label: 'Definition' },
    { type: 'text', key: 'module', label: 'Module' },
    { type: 'select', key: 'deprecated', label: 'Deprecated', options: TRUE_FALSE, onlyWhenOne: true },
    ...CODE_LIST_TABLE.filters,
    // The source branch is chosen beside the search box; it is part of the query.
    { type: 'text', key: 'releaseId', label: 'Source branch', hidden: true },
  ],
});

/** What the list always applies, and so what decides which branches are offered; not what the user searches by. */
const FIXED_LIST_PARAMS = { access: 'CanView', ownedByDeveloper: 'false' };

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [ListPageComponent, TitleWithLibrarySelector, ScoreTableViewComponent_1, MatFormField, MatLabel, MatSelect, FormsModule, MatSelectTrigger, MatOption, MatSelectSearchComponent, ReactiveFormsModule, MatIcon, MatDivider, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, NgStyle, MatTooltip, RouterLink, FaIconComponent, ScoreDetailDefDirective, MatCard, MatCardHeader, MatCardSubtitle, MatCardContent, ScoreCompactDefDirective, RecordCompactRowComponent, MatButton, AsyncPipe, DatePipe, HighlightSearch, SeparatePipe],
  selector: 'score-code-list-uplift',
  styleUrl: './code-list-uplift.component.css',
  templateUrl: './code-list-uplift.component.html'
})
export class CodeListUpliftComponent {
  private service = inject(CodeListService);
  private releaseService = inject(ReleaseService);
  private libraryService = inject(LibraryService);
  private auth = inject(AuthService);
  private confirmDialogService = inject(ConfirmDialogService);
  private snackBar = inject(MatSnackBar);
  private router = inject(Router);
  webPageInfo = inject(WebPageInfoService);

  faLocationArrow = faLocationArrow;
  title = 'Uplift Code List';
  /** Where the chosen branch is remembered. */
  private readonly cookieType = 'CC';

  readonly libraryChoice = new LibraryChoice(this.auth);
  /** What the compact row shows of a code list: made once for a row. */
  readonly compactRecord = memoizeRow(codeListCompactRecord);

  readonly columns = createTableColumns(CODE_LIST_UPLIFT_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<CodeListListEntry>>(ScoreTableViewComponent);
  selection = new SelectionModel<CodeListListEntry>(false, []);

  /** The list is of a library and a source branch: it waits for them. */
  readonly ready = signal(false);
  readonly extraParams = signal<Record<string, string>>({});
  /** While a code list is being uplifted. */
  readonly busy = signal(false);

  readonly load = (params: HttpParams) => this.service.getCodeListListPage(params)
    .pipe(selectionClearedOnLoad(() => this.selection));

  releases: ReleaseSummary[] = [];
  sourceRelease: ReleaseSummary;
  targetRelease: ReleaseSummary;
  sourceReleaseListFilterCtrl: FormControl = new FormControl();
  sourceReleaseFilteredList: ReplaySubject<ReleaseSummary[]> = new ReplaySubject<ReleaseSummary[]>(1);
  targetReleaseListFilterCtrl: FormControl = new FormControl();
  targetReleaseFilteredList: ReplaySubject<ReleaseSummary[]> = new ReplaySubject<ReleaseSummary[]>(1);

  get targetReleaseList(): ReleaseSummary[] {
    const sourceRelease: ReleaseSummary = this.sourceRelease;
    if (!!sourceRelease) {
      return this.releases.filter(val => val.releaseId > sourceRelease.releaseId);
    }
    return [];
  }

  constructor() {
    if (this.auth.getUserToken().roles.includes('developer')) {
      this.snackBar.open('Unauthorized access.', '', {
        duration: 3000,
      });
      this.router.navigateByUrl('/');
      return;
    }
    afterNextRender(() => this.start());
  }

  /** The branches whose code lists can be uplifted: those that have any. The target can be any newer branch. */
  get sourceReleaseList(): ReleaseSummary[] {
    return this.releases.filter(e => !!e.count);
  }

  /** Once the table view has the query of the URL: the library that it works for, and the branches. */
  private start() {
    this.libraryService.getLibrarySummaryList().subscribe(libraries => {
      this.libraryChoice.init(libraries);
      this.applyLibrary();

      this.releaseService.getReleaseSummaryListWithCount('code-lists', this.libraryChoice.library?.libraryId, ['Published'], { filter: FIXED_LIST_PARAMS }).subscribe(releases => {
        this.initReleases(releases);
        this.ready.set(true);
      });
    });
  }

  /** The code lists that the user can view, which are not the developers'. */
  private applyLibrary() {
    this.extraParams.set({ libraryId: '' + this.libraryChoice.library?.libraryId, ...FIXED_LIST_PARAMS });
  }

  /** The code lists of the source branch are listed. */
  private applySourceRelease() {
    this.view().setFilter('releaseId', '' + (this.sourceRelease?.releaseId || 0));
  }

  onSourceReleaseChange(source: ReleaseSummary) {
    saveBranch(this.auth.getUserToken(), this.cookieType, source.releaseId);

    this.targetRelease = undefined;
    this.selection.clear();
    this.applySourceRelease();
    this.view().onSearch();

    // Reset targetReleaseFilteredList using targetReleaseList
    initFilter(this.targetReleaseListFilterCtrl, this.targetReleaseFilteredList, this.targetReleaseList, (e) => e.releaseNum);

    const targetReleaseList = this.targetReleaseList;
    if (targetReleaseList.length > 0) {
      this.targetRelease = targetReleaseList[0];
    }
  }

  initReleases(releases: ReleaseSummary[]) {
    this.releases = releases.filter(e => !e.workingRelease);
    this.selection.clear();
    if (this.sourceReleaseList.length === 0) {
      this.sourceRelease = undefined;
      this.targetRelease = undefined;
    } else {
      const savedReleaseId = loadBranch(this.auth.getUserToken(), this.cookieType);
      if (savedReleaseId) {
        this.sourceRelease = this.sourceReleaseList.filter(e => e.releaseId === savedReleaseId)[0];
        if (!this.sourceRelease) {
          this.sourceRelease = this.sourceReleaseList[0];
          saveBranch(this.auth.getUserToken(), this.cookieType, this.sourceRelease.releaseId);
        }
      } else {
        this.sourceRelease = this.sourceReleaseList[0];
      }

      initFilter(this.sourceReleaseListFilterCtrl, this.sourceReleaseFilteredList, this.sourceReleaseList, (e) => e.releaseNum);
      initFilter(this.targetReleaseListFilterCtrl, this.targetReleaseFilteredList, this.targetReleaseList, (e) => e.releaseNum);

      // The Target Branch of the previous library must not stay when this library has no newer release.
      this.targetRelease = this.targetReleaseList[0];
    }
    this.applySourceRelease();
  }

  onLibraryChange(library: LibrarySummary) {
    this.libraryChoice.choose(library);
    this.releaseService.getReleaseSummaryListWithCount('code-lists', library.libraryId, ['Published'], { filter: FIXED_LIST_PARAMS }).subscribe(releases => {
      this.initReleases(releases);
      // A change of the library's parameter searches by itself.
      this.applyLibrary();
    });
  }

  next() {
    const selectedBieList = this.selection.selected[0];
    this.busy.set(true);
    this.service.uplift(selectedBieList, this.targetRelease.releaseId)
        .pipe(finalize(() => {
          this.busy.set(false);
        }))
        .subscribe(result => {
          this.snackBar.open('Uplifted', '', {
            duration: 3000,
          });

          if (result.duplicatedValues?.length > 0) {
            const dialogConfig = this.confirmDialogService.newConfig();
            dialogConfig.data.header = 'Overwritten Values';
            dialogConfig.data.content = [
              'These values are overwritten with the values of the target release.'
            ];

            result.duplicatedValues.forEach(e => {
              dialogConfig.data.content.push(' - ' + e);
            });

            this.confirmDialogService.open(dialogConfig).afterClosed()
                .subscribe(_ => {
                  this.router.navigateByUrl('/code_list/' + result.codeListManifestId);
                });

          } else {
            this.router.navigateByUrl('/code_list/' + result.codeListManifestId);
          }
        });
  }

}

