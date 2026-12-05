import { afterNextRender, ChangeDetectionStrategy, Component, inject, signal, viewChild } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { SelectionModel } from '@angular/cdk/collections';
import { Router } from '@angular/router';
import { faLocationArrow } from '@fortawesome/free-solid-svg-icons';
import { CodeListListEntry } from '../domain/code-list';
import { CodeListService } from '../domain/code-list.service';
import { CODE_LIST_TABLE } from '../domain/code-list.table';
import { AuthService } from '../../authentication/auth.service';
import { WebPageInfoService } from '../../basis/basis.service';
import { ReleaseSummary } from '../../release-management/domain/release';
import { ReleaseChoice } from '../../release-management/domain/release-choice';
import { ReleaseService } from '../../release-management/domain/release.service';
import { createTableColumns, defineTable, ScoreTableViewComponent } from '../../common/score-table';
import { LibrarySummary } from '../../library-management/domain/library';
import { LibraryChoice } from '../../library-management/domain/library-choice';
import { LibraryService } from '../../library-management/domain/library.service';
import { memoizeRow } from '../../common/record-compact-row';
import { codeListCompactRecord } from '../domain/code-list-compact';
import { ListPageComponent } from '../../common/list-page/list-page.component';
import { TitleWithLibrarySelector } from '../../common/title-with-library-selector/title-with-library-selector';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../common/score-table/score-table-view.component';
import { BranchSelectorComponent } from '../../common/branch-selector/branch-selector.component';
import { MatDivider } from '@angular/material/list';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { FormsModule } from '@angular/forms';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { NgStyle, DatePipe } from '@angular/common';
import { MatTooltip } from '@angular/material/tooltip';
import { FaIconComponent } from '@fortawesome/angular-fontawesome';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../common/record-compact-row/record-compact-row.component';
import { MatMiniFabButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { HighlightSearch, SeparatePipe } from '../../common/utility';

const WORKING_STATE_LIST = ['WIP', 'Draft', 'Candidate', 'ReleaseDraft', 'Published', 'Deleted'];
const RELEASE_STATE_LIST = ['WIP', 'QA', 'Production', 'Published', 'Deleted'];
const TRUE_FALSE = [{ value: 'true', label: 'True' }, { value: 'false', label: 'False' }];

const CODE_LIST_FOR_DERIVING_TABLE = defineTable({
  ...CODE_LIST_TABLE,
  filters: [
    { type: 'select', key: 'states', label: 'State' },
    { type: 'select', key: 'deprecated', label: 'Deprecated', options: TRUE_FALSE, onlyWhenOne: true },
    ...CODE_LIST_TABLE.filters,
  ],
});

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [ListPageComponent, TitleWithLibrarySelector, ScoreTableViewComponent_1, BranchSelectorComponent, MatDivider, MatFormField, MatLabel, MatInput, FormsModule, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, NgStyle, MatTooltip, FaIconComponent, ScoreCompactDefDirective, RecordCompactRowComponent, MatMiniFabButton, MatIcon, DatePipe, HighlightSearch, SeparatePipe],
  selector: 'score-code-list-for-deriving',
  styleUrl: './code-list-for-deriving.component.css',
  templateUrl: './code-list-for-deriving.component.html'
})
export class CodeListForDerivingComponent {
  private service = inject(CodeListService);
  private releaseService = inject(ReleaseService);
  private libraryService = inject(LibraryService);
  private auth = inject(AuthService);
  private router = inject(Router);
  webPageInfo = inject(WebPageInfoService);

  faLocationArrow = faLocationArrow;
  title = 'Derive Code List';

  readonly libraryChoice = new LibraryChoice(this.auth);
  readonly releaseChoice = new ReleaseChoice(this.auth);
  /** What the compact row shows of a code list: made once for a row. */
  readonly compactRecord = memoizeRow(codeListCompactRecord);

  readonly columns = createTableColumns(CODE_LIST_FOR_DERIVING_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<CodeListListEntry>>(ScoreTableViewComponent);
  selection = new SelectionModel<number>(false, []);

  /** The list is of a library and a branch: it waits for them, and loads again when another one is chosen. */
  readonly ready = signal(false);
  readonly extraParams = signal<Record<string, string>>({});
  readonly filterOptions = signal<Record<string, { value: string, label: string }[]>>({ states: [] });

  readonly load = (params: HttpParams) => this.service.getCodeListListPage(params);
  readonly rowKey = (row: CodeListListEntry) => row.codeListManifestId;

  constructor() {
    afterNextRender(() => this.start());
  }

  private start() {
    this.libraryService.getLibrarySummaryList().subscribe(libraries => {
      this.libraryChoice.init(libraries);
      this.releaseService.getReleaseSummaryList(this.libraryChoice.library?.libraryId, ['Published']).subscribe(releases => {
        this.releaseChoice.init(releases, 0);
        this.applyChoices();
        // The published code lists, to begin with; set once the first render is over.
        this.view().setFilter('states', ['Published']);
        this.ready.set(true);
      });
    });
  }

  /** The library and the branch that the list is of. Returns whether the parameters for the endpoint changed. */
  private applyChoices(): boolean {
    const states = this.releaseChoice.release?.workingRelease ? WORKING_STATE_LIST : RELEASE_STATE_LIST;
    this.filterOptions.update(options => ({ ...options, states: states.map(e => ({ value: e, label: e })) }));
    const params = {
      libraryId: '' + this.libraryChoice.library?.libraryId,
      releaseId: '' + (this.releaseChoice.release?.releaseId || 0)
    };
    if (JSON.stringify(params) === JSON.stringify(this.extraParams())) {
      return false;
    }
    this.extraParams.set(params);
    return true;
  }

  onBranchChange(release: ReleaseSummary) {
    this.releaseChoice.choose(release);
    this.selection.clear();
    this.applyChoices();
  }

  onLibraryChange(library: LibrarySummary) {
    this.libraryChoice.choose(library);
    this.selection.clear();
    this.releaseService.getReleaseSummaryList(library.libraryId, ['Published']).subscribe(releases => {
      this.releaseChoice.init(releases);
      this.applyChoices();
    });
  }

  /** Derives a code list from the selected one, as the code list page does, and opens the new code list. */
  next() {
    if (this.selection.selected.length === 0 || !this.releaseChoice.release) {
      return;
    }
    this.service.create(this.releaseChoice.release.releaseId, this.selection.selected[0]).subscribe(resp => {
      this.router.navigate(['/code_list/' + resp.codeListManifestId]);
    });
  }
}
