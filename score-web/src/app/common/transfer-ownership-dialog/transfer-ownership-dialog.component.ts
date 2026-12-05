import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { SelectionModel } from '@angular/cdk/collections';
import { MAT_DIALOG_DATA, MatDialogRef, MatDialogClose } from '@angular/material/dialog';
import { AccountListService } from '../../account-management/domain/account-list.service';
import { AccountListEntry } from '../../account-management/domain/accounts';
import { ACCOUNT_TABLE } from '../../account-management/domain/account.table';
import { AuthService } from '../../authentication/auth.service';
import { createTableColumns, defineTable } from '../score-table';
import { CompactRecord, memoizeRow } from '../../common/record-compact-row';
import { AccountCompactSource, accountCompactRecord } from '../../account-management/domain/account-compact';
import { DialogPageComponent } from '../dialog-page/dialog-page.component';
import { selectionClearedOnLoad } from '../score-table/selection-cleared-on-load';
import { ScoreTableViewComponent } from '../score-table/score-table-view.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../score-table/score-column-def.directive';
import { ScoreCompactDefDirective } from '../score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../record-compact-row/record-compact-row.component';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';

/** The account list, to choose who the ownership goes to: the role is given by the one who opens the dialog. */
const TRANSFER_OWNERSHIP_TABLE = defineTable({
  ...ACCOUNT_TABLE,
  filters: [ACCOUNT_TABLE.filters[0], ACCOUNT_TABLE.filters[1]],
});

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DialogPageComponent, ScoreTableViewComponent, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, ScoreCompactDefDirective, RecordCompactRowComponent, MatButton, MatIcon, MatDialogClose],
  selector: 'score-transfer-ownership-dialog',
  styleUrl: './transfer-ownership-dialog.component.css',
  templateUrl: './transfer-ownership-dialog.component.html'
})
export class TransferOwnershipDialogComponent {
  dialogRef = inject<MatDialogRef<TransferOwnershipDialogComponent>>(MatDialogRef);
  private auth = inject(AuthService);
  private accountService = inject(AccountListService);
  data = inject(MAT_DIALOG_DATA);

  /** What the compact row shows of an account: made once for a row. */
  readonly compactRecord = memoizeRow((account: AccountCompactSource): CompactRecord => accountCompactRecord(account, { status: true }));

  readonly columns = createTableColumns(TRANSFER_OWNERSHIP_TABLE);
  selection = new SelectionModel<AccountListEntry>(false, []);

  /** Not the requester; and, of the roles and the business contexts that the dialog is opened for. */
  readonly extraParams: Record<string, string> = this.extraParamsOf();

  readonly load = (params: HttpParams) => this.accountService.getAccountsListPage(params)
    .pipe(selectionClearedOnLoad(() => this.selection));

  private extraParamsOf(): Record<string, string> {
    const params: Record<string, string> = { excludeRequester: 'true' };
    if (this.auth.getUserToken().tenant.enabled && this.data?.businessCtxIds?.length > 0) {
      params['businessCtxIds'] = this.data.businessCtxIds.join(',');
    }
    if (this.data && this.data.roles) {
      params['roles'] = this.data.roles.join(',');
    }
    return params;
  }

  onNoClick(): void {
    this.dialogRef.close();
  }
}
