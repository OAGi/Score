import { afterNextRender, ChangeDetectionStrategy, Component, inject, signal, viewChild } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { SelectionModel } from '@angular/cdk/collections';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { BieCopyService } from './domain/bie-copy.service';
import { BusinessContextService } from '../../context-management/business-context/domain/business-context.service';
import { BusinessContextSummary } from '../../context-management/business-context/domain/business-context';
import { BieListEntry } from '../bie-list/domain/bie-list';
import { BieListService } from '../bie-list/domain/bie-list.service';
import { BIE_FILTERS as F, BIE_TABLE, BIE_URL_FILTERS } from '../bie-list/domain/bie.table';
import { base64Decode, base64Encode, saveBooleanProperty, PastTensePipe } from '../../common/utility';
import { ReleaseSummary } from '../../release-management/domain/release';
import { ReleaseService } from '../../release-management/domain/release.service';
import { AuthService } from '../../authentication/auth.service';
import { WebPageInfoService } from '../../basis/basis.service';
import { createTableColumns, defineTable, queryToUrl, ScoreTableViewComponent } from '../../common/score-table';
import { MultiActionsSnackBarComponent } from '../../common/multi-actions-snack-bar/multi-actions-snack-bar.component';
import { LibrarySummary } from '../../library-management/domain/library';
import { LibraryChoice } from '../../library-management/domain/library-choice';
import { LibraryService } from '../../library-management/domain/library.service';
import { ListPageComponent } from '../../common/list-page/list-page.component';
import { TitleWithLibrarySelector } from '../../common/title-with-library-selector/title-with-library-selector';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../common/score-table/score-table-view.component';
import { BranchSelectorComponent } from '../../common/branch-selector/branch-selector.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { NgStyle, DatePipe } from '@angular/common';
import { MatTooltip } from '@angular/material/tooltip';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { BieCompactRowComponent } from '../bie-compact-row/bie-compact-row.component';
import { MatButton } from '@angular/material/button';
import { TranslatePipe } from '@ngx-translate/core';
import { selectionClearedOnLoad } from '../../common/score-table/selection-cleared-on-load';

const BIE_COPY_TABLE = defineTable({
  ...BIE_TABLE,
  filters: [F.states, F.businessContext, F.version, F.remark, F.deprecated, F.owner, F.updater, F.updatedDate, F.releaseIds,
    ...BIE_URL_FILTERS,
    // The business contexts that the copy is for: kept in the URL, as the previous step gave them.
    { type: 'text', key: 'bizCtxIds', label: 'Business contexts', hidden: true }],
});

/** What the list always applies, and so what decides which branches are offered; not what the user searches by. */
const FIXED_LIST_PARAMS = { access: 'CanView' };

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [ListPageComponent, TitleWithLibrarySelector, ScoreTableViewComponent_1, BranchSelectorComponent, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, NgStyle, MatTooltip, RouterLink, ScoreCompactDefDirective, BieCompactRowComponent, MatButton, TranslatePipe, DatePipe, PastTensePipe],
  selector: 'score-bie-copy-asccp',
  styleUrl: './bie-copy-profile-bie.component.css',
  templateUrl: './bie-copy-profile-bie.component.html'
})
export class BieCopyProfileBieComponent {
  private bizCtxService = inject(BusinessContextService);
  private service = inject(BieCopyService);
  private bieListService = inject(BieListService);
  private releaseService = inject(ReleaseService);
  private libraryService = inject(LibraryService);
  private auth = inject(AuthService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);
  private snackBar = inject(MatSnackBar);
  webPageInfo = inject(WebPageInfoService);

  title = 'Copy BIE';
  subtitle = 'Select BIE';

  bizCtxIds: number[] = [];
  bizCtxList: BusinessContextSummary[] = [];

  readonly libraryChoice = new LibraryChoice(this.auth);
  readonly columns = createTableColumns(BIE_COPY_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<BieListEntry>>(ScoreTableViewComponent);
  selection = new SelectionModel<BieListEntry>(false, []);

  /** The list is of a library, for the business contexts: it waits for them. */
  readonly ready = signal(false);
  readonly extraParams = signal<Record<string, string>>({});

  // The business contexts are only kept in the URL: the endpoint is not asked for them.
  readonly load = (params: HttpParams) => this.bieListService.getBieListPage(params.delete('bizCtxIds'))
    .pipe(selectionClearedOnLoad(() => this.selection));

  HIDE_UNUSED_PROPERTY_KEY = 'BIE-Settings-Hide-Unused';

  constructor() {
    afterNextRender(() => this.start());
  }

  /** Once the table view has the query of the URL: the business contexts and the library that it works for. */
  private start() {
    this.libraryService.getLibrarySummaryList().subscribe(libraries => {
      this.libraryChoice.init(libraries);
      this.applyLibrary();

      // The business contexts are in the URL: as a parameter, or in the query.
      const bizCtxIds = this.route.snapshot.queryParamMap.get('bizCtxIds') || (this.view().filterValue('bizCtxIds') as string);
      this.view().setFilter('bizCtxIds', bizCtxIds);
      this.bizCtxService.getBusinessContextsByBizCtxIds(bizCtxIds.split(',').map(e => Number(e))).subscribe(resp => {
        this.bizCtxIds = resp.map(e => e.businessContextId);
        this.bizCtxList = resp;
        // Issue #1625
        this.view().setFilter('businessContext', this.bizCtxList.map(e => e.name).join(', '));

        this.releaseService.getReleaseSummaryListWithCount('bies', this.libraryChoice.library?.libraryId, ['Published'], { filter: FIXED_LIST_PARAMS, dropEmpty: true }).subscribe(releases => {
          this.initReleases(releases);
          this.ready.set(true);
        });
      }, err => {
        console.error(err);
      });
    });
  }

  /** Only what the user can view. */
  private applyLibrary() {
    this.extraParams.set({ libraryId: '' + this.libraryChoice.library?.libraryId, ...FIXED_LIST_PARAMS });
  }

  /** The branches of the library that the BIEs can be of, and those chosen. */
  releases: ReleaseSummary[] = [];
  selectedReleases: ReleaseSummary[] = [];

  /** The branches that the URL asks for are among those of the library. */
  private initReleases(releases: ReleaseSummary[]) {
    this.releases = releases.filter(e => !e.workingRelease && e.state === 'Published');
    const requested = (this.view().filterValue('releaseIds') as string[] | undefined) ?? [];
    this.selectedReleases = requested.map(id => this.releases.find(r => '' + r.releaseId === id)).filter(e => !!e);
    this.applyReleases();
  }

  /** The branches that are chosen go to the query: searching is the user's (or the library's change's) call. */
  applyReleases() {
    // The list is about to show other BIEs: one that was selected from the previous list must not be copied.
    this.selection.clear();
    this.view().setFilter('releaseIds', this.selectedReleases.map(e => '' + e.releaseId));
  }

  get businessContextNames(): string {
    if (!this.bizCtxList) {
      return '';
    } else {
      return this.bizCtxList.map(e => e.name).join(', ');
    }
  }

  onLibraryChange(library: LibrarySummary) {
    this.libraryChoice.choose(library);
    this.selectedReleases = [];
    this.applyReleases();
    this.releaseService.getReleaseSummaryListWithCount('bies', library.libraryId, ['Published'], { filter: FIXED_LIST_PARAMS, dropEmpty: true }).subscribe(releases => {
      this.initReleases(releases);
      // A change of the library's parameter searches by itself.
      this.applyLibrary();
    });
  }

  /** The search part of a link to the list that shows the BIE (a `q=` of the current query, with what the link says). */
  linkQuery(extras: { [key: string]: any }): string {
    const q = queryToUrl(BIE_COPY_TABLE, this.view().query);
    let params = new HttpParams({ fromString: base64Decode(q.substring('q='.length)) });
    Object.keys(extras).forEach(key => {
      params = params.set(key, extras[key]);
    });
    return 'q=' + base64Encode(params.toString());
  }

  back() {
    this.router.navigateByUrl('/profile_bie/copy');
  }

  copy() {
    const topLevelAsbiepId: number = this.selection.selected[0].topLevelAsbiepId;
    this.service.copy(topLevelAsbiepId, this.bizCtxIds).subscribe(_ => {
      this.snackBar.openFromComponent(MultiActionsSnackBarComponent, {
        data: {
          titleIcon: 'info',
          title: 'Request Received',
          message: 'This may take a moment, so please check back shortly.'
        }
      });

      // Issue #1366
      // 'Hide Unused' option must be turned off after BIE creation.
      saveBooleanProperty(this.auth.getUserToken(), this.HIDE_UNUSED_PROPERTY_KEY, false);

      this.router.navigateByUrl('/profile_bie');
    });
  }

}
