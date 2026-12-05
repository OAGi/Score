import { afterNextRender, ChangeDetectionStrategy, Component, inject, signal, viewChild } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { SelectionModel } from '@angular/cdk/collections';
import { Router, RouterLink } from '@angular/router';
import { ReplaySubject } from 'rxjs';
import { BieListEntry } from '../bie-list/domain/bie-list';
import { BieListService } from '../bie-list/domain/bie-list.service';
import { BIE_FILTERS as F, BIE_TABLE, BIE_URL_FILTERS } from '../bie-list/domain/bie.table';
import { base64Decode, base64Encode, initFilter, loadBranch, saveBranch, PastTensePipe } from '../../common/utility';
import { ReleaseSummary } from '../../release-management/domain/release';
import { ReleaseService } from '../../release-management/domain/release.service';
import { AuthService } from '../../authentication/auth.service';
import { WebPageInfoService } from '../../basis/basis.service';
import { createTableColumns, defineTable, queryToUrl, ScoreTableViewComponent } from '../../common/score-table';
import { LibrarySummary } from '../../library-management/domain/library';
import { LibraryChoice } from '../../library-management/domain/library-choice';
import { LibraryService } from '../../library-management/domain/library.service';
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
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { BieCompactRowComponent } from '../bie-compact-row/bie-compact-row.component';
import { MatButton } from '@angular/material/button';
import { TranslatePipe } from '@ngx-translate/core';
import { selectionClearedOnLoad } from '../../common/score-table/selection-cleared-on-load';

const BIE_UPLIFT_TABLE = defineTable({
  ...BIE_TABLE,
  filters: [F.states, F.businessContext, F.version, F.remark, F.deprecated, F.owner, F.updater, F.updatedDate, F.releaseIds,
    ...BIE_URL_FILTERS],
});

/** What the list always applies, and so what decides which branches are offered; not what the user searches by. */
const FIXED_LIST_PARAMS = { access: 'CanView' };

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [ListPageComponent, TitleWithLibrarySelector, ScoreTableViewComponent_1, MatFormField, MatLabel, MatSelect, FormsModule, MatSelectTrigger, MatOption, MatSelectSearchComponent, ReactiveFormsModule, MatIcon, MatDivider, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, NgStyle, MatTooltip, RouterLink, ScoreCompactDefDirective, BieCompactRowComponent, MatButton, AsyncPipe, DatePipe, TranslatePipe, PastTensePipe],
  selector: 'score-bie-uplift-profile-bie',
  styleUrl: './bie-uplift-profile-bie.component.css',
  templateUrl: './bie-uplift-profile-bie.component.html'
})
export class BieUpliftProfileBieComponent {
  private bieListService = inject(BieListService);
  private releaseService = inject(ReleaseService);
  private libraryService = inject(LibraryService);
  private auth = inject(AuthService);
  private router = inject(Router);
  webPageInfo = inject(WebPageInfoService);

  title = 'Uplift BIE';
  subtitle = 'Select BIE';

  readonly libraryChoice = new LibraryChoice(this.auth);
  readonly columns = createTableColumns(BIE_UPLIFT_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<BieListEntry>>(ScoreTableViewComponent);
  selection = new SelectionModel<BieListEntry>(false, []);

  /** The list is of a library and a source branch: it waits for them. */
  readonly ready = signal(false);
  readonly extraParams = signal<Record<string, string>>({});

  readonly load = (params: HttpParams) => this.bieListService.getBieListPage(params)
    .pipe(selectionClearedOnLoad(() => this.selection));

  releases: ReleaseSummary[] = [];
  sourceRelease: ReleaseSummary;
  targetRelease: ReleaseSummary;
  sourceReleaseListFilterCtrl: FormControl = new FormControl();
  sourceReleaseFilteredList: ReplaySubject<ReleaseSummary[]> = new ReplaySubject<ReleaseSummary[]>(1);
  targetReleaseListFilterCtrl: FormControl = new FormControl();
  targetReleaseFilteredList: ReplaySubject<ReleaseSummary[]> = new ReplaySubject<ReleaseSummary[]>(1);

  /** The branches whose BIEs can be uplifted: those that have any. The target can be any newer branch. */
  get sourceReleaseList(): ReleaseSummary[] {
    return this.releases.filter(e => !!e.count);
  }

  get targetReleaseList(): ReleaseSummary[] {
    const sourceRelease: ReleaseSummary = this.sourceRelease;
    if (!!sourceRelease) {
      return this.releases.filter(val => val.releaseId > sourceRelease.releaseId);
    }
    return [];
  }

  constructor() {
    afterNextRender(() => this.start());
  }

  /** Once the table view has the query of the URL: the library that it works for, and the branches. */
  private start() {
    this.libraryService.getLibrarySummaryList().subscribe(libraries => {
      this.libraryChoice.init(libraries);
      this.applyLibrary();

      this.releaseService.getReleaseSummaryListWithCount('bies', this.libraryChoice.library?.libraryId, ['Published'], { filter: FIXED_LIST_PARAMS }).subscribe(releases => {
        this.initReleases(releases);
        this.ready.set(true);
      });
    });
  }

  /** Only what the user can view. */
  private applyLibrary() {
    this.extraParams.set({ libraryId: '' + this.libraryChoice.library?.libraryId, ...FIXED_LIST_PARAMS });
  }

  /** The BIEs of the source branch are listed. */
  private applySourceRelease() {
    this.view().setFilter('releaseIds', (!!this.sourceRelease) ? ['' + this.sourceRelease.releaseId] : []);
  }

  onSourceReleaseChange(source: ReleaseSummary) {
    saveBranch(this.auth.getUserToken(), 'BIE', source.releaseId);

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
    // The branches of the previous library must not stay when this library has none to choose.
    this.sourceRelease = undefined;
    this.targetRelease = undefined;
    this.selection.clear();
    if (this.sourceReleaseList.length > 0) {
      const savedReleaseId = loadBranch(this.auth.getUserToken(), 'BIE');
      if (savedReleaseId) {
        this.sourceRelease = this.sourceReleaseList.filter(e => e.releaseId === savedReleaseId)[0];
        if (!this.sourceRelease) {
          this.sourceRelease = this.sourceReleaseList[0];
          saveBranch(this.auth.getUserToken(), 'BIE', this.sourceRelease.releaseId);
        }
      } else {
        this.sourceRelease = this.sourceReleaseList[0];
      }

      initFilter(this.sourceReleaseListFilterCtrl, this.sourceReleaseFilteredList, this.sourceReleaseList, (e) => e.releaseNum);
      initFilter(this.targetReleaseListFilterCtrl, this.targetReleaseFilteredList, this.targetReleaseList, (e) => e.releaseNum);

      const targetReleaseList = this.targetReleaseList;
      if (targetReleaseList.length > 0) {
        this.targetRelease = targetReleaseList[0];
      }
    } else {
      initFilter(this.sourceReleaseListFilterCtrl, this.sourceReleaseFilteredList, [], (e) => e.releaseNum);
      initFilter(this.targetReleaseListFilterCtrl, this.targetReleaseFilteredList, [], (e) => e.releaseNum);
    }
    this.applySourceRelease();
  }

  onLibraryChange(library: LibrarySummary) {
    this.libraryChoice.choose(library);
    this.releaseService.getReleaseSummaryListWithCount('bies', library.libraryId, ['Published'], { filter: FIXED_LIST_PARAMS }).subscribe(releases => {
      this.initReleases(releases);
      // A change of the library's parameter searches by itself.
      this.applyLibrary();
    });
  }

  /** The search part of a link to the list that shows the BIE (a `q=` of the current query, with what the link says). */
  linkQuery(extras: { [key: string]: any }): string {
    const q = queryToUrl(BIE_UPLIFT_TABLE, this.view().query);
    let params = new HttpParams({ fromString: base64Decode(q.substring('q='.length)) });
    Object.keys(extras).forEach(key => {
      params = params.set(key, extras[key]);
    });
    return 'q=' + base64Encode(params.toString());
  }

  next() {
    const selectedBieList = this.selection.selected[0];
    this.router.navigate(['/profile_bie/uplift/' + selectedBieList.topLevelAsbiepId], { queryParams: { targetReleaseId: this.targetRelease.releaseId } });
  }

}
