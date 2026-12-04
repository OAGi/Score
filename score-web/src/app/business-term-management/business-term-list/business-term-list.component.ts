import { ChangeDetectionStrategy, Component, inject, viewChild } from '@angular/core';
import { SelectionModel } from '@angular/cdk/collections';
import { HttpParams } from '@angular/common/http';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { BusinessTermListEntry } from '../domain/business-term';
import { BusinessTermService } from '../domain/business-term.service';
import { BUSINESS_TERM_TABLE } from '../domain/business-term.table';
import { defineTable } from '../../common/score-table';
import { BusinessTermWhereUsedDialogComponent } from '../business-term-where-used-dialog/business-term-where-used-dialog.component';
import { ConfirmDialogService } from '../../common/confirm-dialog/confirm-dialog.service';
import { createTableColumns, ScoreTableViewComponent } from '../../common/score-table';
import { BusinessTermImportDialogComponent } from '../business-term-import-dialog/business-term-import-dialog.component';
import { BatchImportResult } from '../business-term-import-dialog/business-term-import.model';
import { CompactRecord, memoizeRow } from '../../common/record-compact-row';
import { businessTermCompactRecord } from '../domain/business-term-compact';
import { ListPageComponent } from '../../common/list-page/list-page.component';
import { ResponsiveButtonComponent } from '../../common/responsive-button/responsive-button.component';
import { MatButton, MatIconButton } from '@angular/material/button';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../common/score-table/score-table-view.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { RouterLink } from '@angular/router';
import { MatMenuTrigger, MatMenu, MatMenuItem } from '@angular/material/menu';
import { MatIcon } from '@angular/material/icon';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../common/record-compact-row/record-compact-row.component';
import { DatePipe } from '@angular/common';
import { HighlightSearch } from '../../common/utility';

/** The list adds a row menu to the table that it shares with the dialog that assigns business terms to a BIE. */
const BUSINESS_TERM_LIST_TABLE = defineTable({
  ...BUSINESS_TERM_TABLE,
  fixed: [{ id: 'more', position: 'end', width: 40 }],
});

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [ListPageComponent, ResponsiveButtonComponent, MatButton, ScoreTableViewComponent_1, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, RouterLink, MatIconButton, MatMenuTrigger, MatIcon, ScoreCompactDefDirective, RecordCompactRowComponent, MatMenu, MatMenuItem, DatePipe, HighlightSearch],
  selector: 'score-business-term-list',
  templateUrl: './business-term-list.component.html'
})
export class BusinessTermListComponent {
  private service = inject(BusinessTermService);
  private dialog = inject(MatDialog);
  private confirmDialogService = inject(ConfirmDialogService);
  private snackBar = inject(MatSnackBar);

  /** What the compact row shows of a business term: made once for a row. */
  readonly compactRecord = memoizeRow(businessTermCompactRecord);

  readonly columns = createTableColumns(BUSINESS_TERM_LIST_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<BusinessTermListEntry>>(ScoreTableViewComponent);
  selection = new SelectionModel<number>(true, []);
  contextMenuItem: BusinessTermListEntry;

  readonly load = (params: HttpParams) => this.service.getBusinessTermListPage(params);
  readonly rowKey = (row: BusinessTermListEntry) => row.businessTermId;
  readonly rowSelectable = (row: BusinessTermListEntry) => !row.used;

  openWhereUsedDialog(term: BusinessTermListEntry) {
    this.dialog.open(BusinessTermWhereUsedDialogComponent, {
      width: '960px',
      maxWidth: '90vw',
      maxHeight: '90vh',
      panelClass: 'score-centered-dialog-panel',
      autoFocus: false,
      data: { businessTermId: term.businessTermId, businessTerm: term.businessTerm }
    });
  }

  openImportDialog() {
    const ref = this.dialog.open(BusinessTermImportDialogComponent, {
      width: '80vw',
      maxWidth: '90vw',
      maxHeight: '90vh',
      panelClass: 'score-centered-dialog-panel',
      autoFocus: false,
      disableClose: false
    });
    ref.afterClosed().subscribe((result?: BatchImportResult) => {
      if (result && (result.createdCount + result.updatedCount) > 0) {
        this.view().reload();
      }
    });
  }

  discard() {
    const businessTermIds = this.selection.selected;
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Discard ' + (businessTermIds.length > 1 ? 'business terms' : 'business term') + '?';
    dialogConfig.data.content = [
      'Are you sure you want to discard selected ' + (businessTermIds.length > 1 ? 'business terms' : 'business term') + '?',
      'The ' + (businessTermIds.length > 1 ? 'business terms' : 'business term') + ' will be permanently removed.'
    ];
    dialogConfig.data.action = 'Discard';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.service.delete(...businessTermIds).subscribe(_ => {
            this.snackBar.open('Discarded', '', {
              duration: 3000,
            });
            this.selection.clear();
            this.view().reload();
          }, err => {
            this.snackBar.open('Discard\'s forbidden! The business term is used.', '', {
              duration: 5000,
            });
          });
        }
      });
  }
}
