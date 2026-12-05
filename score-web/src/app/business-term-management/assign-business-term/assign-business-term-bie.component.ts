import { afterNextRender, ChangeDetectionStrategy, Component, inject, signal, viewChild } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { SelectionModel } from '@angular/cdk/collections';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../authentication/auth.service';
import { UserToken } from '../../authentication/domain/auth';
import { BIE_FILTERS as F, BIE_TABLE } from '../../bie-management/bie-list/domain/bie.table';
import { BusinessTermService } from '../domain/business-term.service';
import { AsbieBbieListEntry } from '../domain/business-term';
import { WebPageInfoService } from '../../basis/basis.service';
import { ReleaseService } from '../../release-management/domain/release.service';
import { createTableColumns, defineTable, ScoreTableViewComponent } from '../../common/score-table';
import { LibrarySummary } from '../../library-management/domain/library';
import { LibraryChoice } from '../../library-management/domain/library-choice';
import { LibraryService } from '../../library-management/domain/library.service';
import { ListPageComponent } from '../../common/list-page/list-page.component';
import { TitleWithLibrarySelector } from '../../common/title-with-library-selector/title-with-library-selector';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../common/score-table/score-table-view.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { NgStyle, DatePipe } from '@angular/common';
import { MatTooltip } from '@angular/material/tooltip';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { BieCompactRowComponent } from '../../bie-management/bie-compact-row/bie-compact-row.component';
import { MatButton } from '@angular/material/button';

const TYPE_LIST = ['BBIE', 'ASBIE'];

const ASSIGN_BUSINESS_TERM_BIE_TABLE = defineTable({
  ...BIE_TABLE,
  filters: [
    { type: 'select', key: 'types', label: 'Type', options: TYPE_LIST.map(e => ({ value: e, label: e })) },
    F.states, F.businessContext, F.version, F.remark, F.updater, F.updatedDate],
});

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [ListPageComponent, TitleWithLibrarySelector, ScoreTableViewComponent_1, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, NgStyle, MatTooltip, RouterLink, ScoreCompactDefDirective, BieCompactRowComponent, MatButton, DatePipe],
  selector: 'score-bie-create-bie',
  styleUrl: './assign-business-term-bie.component.css',
  templateUrl: './assign-business-term-bie.component.html'
})
export class AssignBusinessTermBieComponent {
  private businessTermService = inject(BusinessTermService);
  private releaseService = inject(ReleaseService);
  private libraryService = inject(LibraryService);
  private auth = inject(AuthService);
  private router = inject(Router);
  webPageInfo = inject(WebPageInfoService);

  title = 'Assign Business Term';
  subtitle = 'Select BIE';

  readonly libraryChoice = new LibraryChoice(this.auth);
  readonly columns = createTableColumns(ASSIGN_BUSINESS_TERM_BIE_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<AsbieBbieListEntry>>(ScoreTableViewComponent);
  /** Kept across pages, sorts and searches: a row is the same BIE by its type and ID, as every load makes new rows. */
  selection = new SelectionModel<AsbieBbieListEntry>(true, [], true,
    (a, b) => a.type === b.type && a.bieId === b.bieId);

  /** The list is of a library, and of the BIEs of all its branches: it waits for them. */
  readonly ready = signal(false);
  readonly extraParams = signal<Record<string, string>>({});

  readonly load = (params: HttpParams) => this.businessTermService.getAsbieBbieListPage(params);

  constructor() {
    afterNextRender(() => this.start());
  }

  /** Once the table view has the query of the URL. */
  private start() {
    // Both kinds of BIE, to begin with.
    if (!this.view().filterValue('types')?.toString()) {
      this.view().setFilter('types', TYPE_LIST);
    }
    this.libraryService.getLibrarySummaryList().subscribe(libraries => {
      this.libraryChoice.init(libraries);
      this.applyLibrary();
    });
  }

  /** The BIEs of the user, of every branch of the library. */
  private applyLibrary() {
    this.releaseService.getReleaseSummaryList(this.libraryChoice.library?.libraryId, ['Published']).subscribe(releases => {
      const params: Record<string, string> = {
        libraryId: '' + this.libraryChoice.library?.libraryId,
        ownerLoginIdList: this.username
      };
      const releaseIds = releases.filter(e => !e.workingRelease).map(e => '' + e.releaseId);
      if (releaseIds.length > 0) {
        params['releaseIds'] = releaseIds.join(',');
      }
      this.extraParams.set(params);
      this.ready.set(true);
    });
  }

  get username(): string {
    const userToken = this.userToken;
    return (userToken) ? userToken.username : undefined;
  }

  get roles(): string[] {
    const userToken = this.userToken;
    return (userToken) ? userToken.roles : undefined;
  }

  get userToken(): UserToken {
    return this.auth.getUserToken();
  }

  /** A BIE that is not the user's, and is in a state that others may not open. */
  canOpen(element: AsbieBbieListEntry): boolean {
    return this.isAdmin || (element.access !== 'Prohibited' && element.access !== 'Unprepared');
  }

  accessRestriction(element: AsbieBbieListEntry): string | undefined {
    if (this.canOpen(element)) {
      return undefined;
    }
    return element.access === 'Prohibited' ? 'Only the owner can access BIE in this state.' : 'This profile BIE is in progress.';
  }

  get isAdmin(): boolean {
    return this.auth.isAdmin();
  }

  onLibraryChange(library: LibrarySummary) {
    this.libraryChoice.choose(library);
    this.applyLibrary();
  }

  get isDeveloper(): boolean {
    const userToken = this.auth.getUserToken();
    return userToken.roles.includes('developer');
  }

  next() {
    const bieIds = this.selection.selected.map(v => v.bieId.toString()).join(',');
    const bieTypes = this.selection.selected.map(v => v.type.toString()).join(',');
    this.router.navigate(['/business_term_management/assign_business_term/create/bt'],
      { queryParams: { bieIds, bieTypes } });
  }
}
