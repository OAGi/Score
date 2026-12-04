import { ChangeDetectionStrategy, Component, inject, OnInit, signal, viewChild } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router, RouterLink } from '@angular/router';
import { finalize } from 'rxjs/operators';
import { AuthService } from '../../../authentication/auth.service';
import { LibraryService } from '../../../library-management/domain/library.service';
import { LibraryChoice } from '../../../library-management/domain/library-choice';
import { LibrarySummary } from '../../../library-management/domain/library';
import { ConfirmDialogService } from '../../../common/confirm-dialog/confirm-dialog.service';
import { createTableColumns, defineTable, ScoreTableViewComponent } from '../../../common/score-table';
import { ModuleService } from '../../domain/module.service';
import { ModuleSetReleaseListEntry } from '../../domain/module';
import { CompactRecord, memoizeRow } from '../../../common/record-compact-row';
import { ListPageComponent } from '../../../common/list-page/list-page.component';
import { TitleWithLibrarySelector } from '../../../common/title-with-library-selector/title-with-library-selector';
import { ResponsiveButtonComponent } from '../../../common/responsive-button/responsive-button.component';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../../common/score-table/score-table-view.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../../common/score-table/score-column-def.directive';
import { MatIconButton } from '@angular/material/button';
import { MatMenuTrigger, MatMenu, MatMenuItem } from '@angular/material/menu';
import { MatIcon } from '@angular/material/icon';
import { ScoreCompactDefDirective } from '../../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../../common/record-compact-row/record-compact-row.component';
import { DatePipe } from '@angular/common';

const MODULE_SET_RELEASE_TABLE = defineTable({
  storageKey: 'TableColumns-ModuleSetReleasePage',
  columns: [
    { id: 'name', label: 'Name', width: 0, sortable: true },
    { id: 'release', label: 'Release Num', width: 300, sortable: true },
    { id: 'default', label: 'Default', width: 80, sortable: true },
    { id: 'lastUpdateTimestamp', label: 'Updated On', header: 'Updated on', width: 160, sortable: true },
  ],
  fixed: [{ id: 'more', position: 'end', width: 40 }],
  defaultSort: { active: 'lastUpdateTimestamp', direction: 'desc' },
  search: { key: 'name', placeholder: 'Search by Name' },
  filters: [
    { type: 'updater', key: 'updaterLoginIdList', label: 'Updater' },
    { type: 'dateRange', key: 'updatedDate', label: 'Updated', httpParam: 'lastUpdatedOn' },
  ],
});

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [ListPageComponent, TitleWithLibrarySelector, ResponsiveButtonComponent, ScoreTableViewComponent_1, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, RouterLink, MatIconButton, MatMenuTrigger, MatIcon, ScoreCompactDefDirective, RecordCompactRowComponent, MatMenu, MatMenuItem, DatePipe],
  selector: 'score-module-set-release-list',
  styleUrl: './module-set-release-list.component.css',
  templateUrl: './module-set-release-list.component.html'
})
export class ModuleSetReleaseListComponent implements OnInit {
  private service = inject(ModuleService);
  private libraryService = inject(LibraryService);
  private auth = inject(AuthService);
  private snackBar = inject(MatSnackBar);
  private confirmDialogService = inject(ConfirmDialogService);
  private router = inject(Router);

  title = 'Module Set Release';
  readonly libraryChoice = new LibraryChoice(this.auth);

  /** What the compact row shows of a module set release: made once for a row. */
  readonly compactRecord = memoizeRow((moduleSetRelease: ModuleSetReleaseListEntry): CompactRecord => ({
    badges: moduleSetRelease.releaseNum ? [{ text: moduleSetRelease.releaseNum }] : [],
    title: moduleSetRelease.name,
    link: '/module_management/module_set_release/' + moduleSetRelease.moduleSetReleaseId,
    meta: [{ label: 'Default', value: moduleSetRelease.isDefault ? 'Yes' : 'No' }],
    updated: moduleSetRelease.lastUpdated ? { when: moduleSetRelease.lastUpdated.when, by: moduleSetRelease.lastUpdated.who?.loginId } : undefined
  }));

  readonly columns = createTableColumns(MODULE_SET_RELEASE_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<ModuleSetReleaseListEntry>>(ScoreTableViewComponent);
  contextMenuItem: ModuleSetReleaseListEntry;

  /** The list is of a library: it waits for the libraries, and loads again when another one is chosen. */
  readonly ready = signal(false);
  readonly extraParams = signal<Record<string, string>>({});
  /** While an item is being discarded. */
  readonly busy = signal(false);

  readonly load = (params: HttpParams) => this.service.getModuleSetReleaseListPage(params);

  ngOnInit() {
    this.libraryService.getLibrarySummaryList().subscribe(libraries => {
      this.libraryChoice.init(libraries);
      this.updateExtraParams();
      this.ready.set(!!this.libraryChoice.library?.libraryId);
    });
  }

  private updateExtraParams() {
    this.extraParams.set({ libraryId: '' + this.libraryChoice.library?.libraryId });
  }

  onLibraryChange(library?: LibrarySummary) {
    this.libraryChoice.choose(library);
    this.updateExtraParams();
  }

  get isDeveloper(): boolean {
    return (this.auth.getUserToken()?.roles ?? []).includes('developer');
  }

  isEditable(item: ModuleSetReleaseListEntry) {
    if (!item) {
      return false;
    }
    return true;
  }

  discard(item: ModuleSetReleaseListEntry) {
    if (!this.isEditable(item)) {
      return;
    }

    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Discard Module Set Release?';
    dialogConfig.data.content = [
      'Are you sure you want to discard this module set release?',
      'The module set will be permanently removed.'
    ];
    dialogConfig.data.action = 'Discard';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.busy.set(true);
          this.service.discardModuleSetRelease(item.moduleSetReleaseId).pipe(finalize(() => {
            this.busy.set(false);
          })).subscribe(_ => {
            this.snackBar.open('Discarded', '', {
              duration: 3000,
            });
            this.view().reload();
          });
        }
      });
  }

  create() {
    if (!this.libraryChoice.library?.libraryId) {
      return;
    }
    this.router.navigateByUrl('/module_management/module_set_release/create');
  }
}
