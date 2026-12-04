import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { SelectionModel } from '@angular/cdk/collections';
import { HttpParams } from '@angular/common/http';
import { MatSnackBar } from '@angular/material/snack-bar';
import { AccountListEntry } from '../domain/accounts';
import { AccountListService } from '../domain/account-list.service';
import { ACCOUNT_TABLE } from '../domain/account.table';
import { ConfirmDialogService } from '../../common/confirm-dialog/confirm-dialog.service';
import { createTableColumns } from '../../common/score-table';
import { CompactRecord, memoizeRow } from '../../common/record-compact-row';
import { selectionClearedOnLoad } from '../../common/score-table/selection-cleared-on-load';
import { AccountCompactSource, accountCompactRecord } from '../../account-management/domain/account-compact';
import { ListPageComponent } from '../../common/list-page/list-page.component';
import { MatButton } from '@angular/material/button';
import { ScoreTableViewComponent } from '../../common/score-table/score-table-view.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../common/record-compact-row/record-compact-row.component';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [ListPageComponent, MatButton, ScoreTableViewComponent, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, ScoreCompactDefDirective, RecordCompactRowComponent],
  selector: 'score-transfer-ownership-list',
  templateUrl: './transfer-ownership-list.component.html'
})
export class TransferOwnershipListComponent {
  private service = inject(AccountListService);
  private confirmDialogService = inject(ConfirmDialogService);
  private snackBar = inject(MatSnackBar);

  /** What the compact row shows of an account: made once for a row. */
  readonly compactRecord = memoizeRow((account: AccountCompactSource): CompactRecord => accountCompactRecord(account, { status: true }));

  readonly columns = createTableColumns(ACCOUNT_TABLE);
  selection = new SelectionModel<AccountListEntry>(false, []);
  /** While the ownership is being transferred. */
  readonly busy = signal(false);

  readonly load = (params: HttpParams) => this.service.getAccountsListPage(params)
    .pipe(selectionClearedOnLoad(() => this.selection));

  transferOwnership(row: AccountListEntry): void {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Transfer Ownership?';
    dialogConfig.data.content = [
      'Are you sure you want to transfer ownership of all components from the user ',
      '\'' + row.username + ' (' + row.loginId + ')\' to you? This action is irreversible.'
    ];
    dialogConfig.data.action = 'Transfer';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.busy.set(true);
          this.service.transferOwnership(row.userId).subscribe(_ => {
            this.busy.set(false);
            this.selection.clear();

            this.snackBar.open('Transferred', '', {
              duration: 3000,
            });
          }, error => {
            this.busy.set(false);
          });
        }
      });
  }
}
