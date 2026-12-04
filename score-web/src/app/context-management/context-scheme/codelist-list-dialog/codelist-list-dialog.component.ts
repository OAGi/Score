import { SelectionModel } from '@angular/cdk/collections';
import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { MatDialogRef } from '@angular/material/dialog';
import { faLocationArrow } from '@fortawesome/free-solid-svg-icons';
import { AuthService } from '../../../authentication/auth.service';
import { CodeListListEntry } from '../../../code-list-management/domain/code-list';
import { CODE_LIST_TABLE } from '../../../code-list-management/domain/code-list.table';
import { CodeListService } from '../../../code-list-management/domain/code-list.service';
import { loadBranch, loadLibrary, saveBranch, saveLibrary, SeparatePipe } from '../../../common/utility';
import { createTableColumns } from '../../../common/score-table';
import { ReleaseSummary, WorkingRelease } from '../../../release-management/domain/release';
import { ReleaseService } from '../../../release-management/domain/release.service';
import { WebPageInfoService } from '../../../basis/basis.service';
import { LibrarySummary } from '../../../library-management/domain/library';
import { LibraryService } from '../../../library-management/domain/library.service';
import { memoizeRow } from '../../../common/record-compact-row';
import { codeListCompactRecord } from '../../../code-list-management/domain/code-list-compact';
import { DialogPageComponent } from '../../../common/dialog-page/dialog-page.component';
import { TitleWithLibrarySelector } from '../../../common/title-with-library-selector/title-with-library-selector';
import { ScoreTableViewComponent } from '../../../common/score-table/score-table-view.component';
import { BranchSelectorComponent } from '../../../common/branch-selector/branch-selector.component';
import { MatDivider } from '@angular/material/list';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatSelect } from '@angular/material/select';
import { MatOption } from '@angular/material/autocomplete';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../../common/score-table/score-column-def.directive';
import { NgStyle, DatePipe } from '@angular/common';
import { MatTooltip } from '@angular/material/tooltip';
import { RouterLink } from '@angular/router';
import { FaIconComponent } from '@fortawesome/angular-fontawesome';
import { ScoreCompactDefDirective } from '../../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../../common/record-compact-row/record-compact-row.component';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { selectionClearedOnLoad } from '../../../common/score-table/selection-cleared-on-load';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DialogPageComponent, TitleWithLibrarySelector, ScoreTableViewComponent, BranchSelectorComponent, MatDivider, MatFormField, MatLabel, MatSelect, MatOption, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, NgStyle, MatTooltip, RouterLink, FaIconComponent, ScoreCompactDefDirective, RecordCompactRowComponent, MatButton, MatIcon, DatePipe, SeparatePipe],
  selector: 'score-context-scheme-value-dialog',
  styleUrl: './codelist-list-dialog.component.css',
  templateUrl: './codelist-list-dialog.component.html'
})
export class CodelistListDialogComponent implements OnInit {
  dialogRef = inject<MatDialogRef<CodelistListDialogComponent>>(MatDialogRef);
  private service = inject(CodeListService);
  private releaseService = inject(ReleaseService);
  private libraryService = inject(LibraryService);
  private auth = inject(AuthService);
  webPageInfo = inject(WebPageInfoService);

  faLocationArrow = faLocationArrow;
  title = 'Code List';
  workingRelease = WorkingRelease;
  releaseStateList = ['Published', 'Production'];
  /** Where the chosen branch is remembered. */
  private readonly cookieType = 'CC';

  /** What the compact row shows of a code list: made once for a row. */
  readonly compactRecord = memoizeRow(codeListCompactRecord);

  readonly columns = createTableColumns(CODE_LIST_TABLE);
  selection = new SelectionModel<CodeListListEntry>(true, []);

  libraries: LibrarySummary[] = [];
  mappedLibraries: { library: LibrarySummary, selected: boolean }[] = [];
  library: LibrarySummary = new LibrarySummary();
  release: ReleaseSummary = new ReleaseSummary();
  releases: ReleaseSummary[] = [];

  /** The table lists what the library and the branch hold, so it waits for them. */
  readonly ready = signal(false);
  readonly extraParams = signal<Record<string, string>>({});

  readonly load = (params: HttpParams) => this.service.getCodeListListPage(params)
    .pipe(selectionClearedOnLoad(() => this.selection));

  ngOnInit() {
    this.libraryService.getLibrarySummaryList().subscribe(libraries => {
      this.initLibraries(libraries);

      this.releaseService.getReleaseSummaryList(this.library.libraryId, ['Published']).subscribe(releases => {
        this.initReleases(releases);
        this.updateExtraParams();
        this.ready.set(true);
      });
    });
  }

  private updateExtraParams() {
    this.extraParams.set({
      libraryId: '' + this.library.libraryId,
      releaseId: '' + (this.release?.releaseId || 0),
      states: this.releaseStateList.join(',')
    });
  }

  onBranchChange() {
    saveBranch(this.auth.getUserToken(), this.cookieType, this.release.releaseId);
    this.updateExtraParams();
  }

  initLibraries(libraries: LibrarySummary[]) {
    this.libraries = libraries;
    if (this.libraries.length > 0) {
      const savedLibraryId = loadLibrary(this.auth.getUserToken());
      if (savedLibraryId) {
        this.library = this.libraries.filter(e => e.libraryId === savedLibraryId)[0];
      }
      if (!this.library || !this.library.libraryId) {
        this.library = this.libraries.find(e => e.isDefault) || this.libraries[0];
      }
      if (this.library) {
        saveLibrary(this.auth.getUserToken(), this.library.libraryId);
      }
      this.mappedLibraries = this.libraries.map(e => {
        return { library: e, selected: (this.library.libraryId === e.libraryId) };
      });
    }
  }

  initReleases(releases: ReleaseSummary[]) {
    this.releases = [...releases];
    if (this.releases.length > 0) {
      if (this.release.releaseId === 0) {
        const savedReleaseId = loadBranch(this.auth.getUserToken(), this.cookieType);
        if (savedReleaseId) {
          this.release = this.releases.filter(e => e.releaseId === savedReleaseId)[0];
          if (!this.release) {
            this.release = this.releases[0];
            saveBranch(this.auth.getUserToken(), this.cookieType, this.release.releaseId);
          }
        }
      } else {
        this.release = this.releases.filter(e => e.releaseId === this.release.releaseId)[0];
      }
    }
    if (!this.release || this.release.releaseId === 0) {
      this.release = this.releases[0];
    }
  }

  onLibraryChange(library: LibrarySummary) {
    this.library = library;
    this.releaseService.getReleaseSummaryList(this.library.libraryId, ['Published']).subscribe(releases => {
      saveLibrary(this.auth.getUserToken(), this.library.libraryId);
      this.initReleases(releases);
      this.updateExtraParams();
    });
  }

  onNoClick(): void {
    this.dialogRef.close();
  }

  onSubmit(): void {
    if (this.selection.selected.length > 0) {
      this.service.getCodeListDetails(this.selection.selected[0].codeListManifestId).subscribe(codeList => {
        return this.dialogRef.close(codeList);
      });
    }
  }
}
