import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { AccountListService } from '../domain/account-list.service';
import { ACCOUNT_TABLE } from '../domain/account.table';
import { createTableColumns } from '../../common/score-table';
import { CompactRecord, memoizeRow } from '../../common/record-compact-row';
import { AccountCompactSource, accountCompactRecord } from '../../account-management/domain/account-compact';
import { ListPageComponent } from '../../common/list-page/list-page.component';
import { ResponsiveButtonComponent } from '../../common/responsive-button/responsive-button.component';
import { ScoreTableViewComponent } from '../../common/score-table/score-table-view.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { RouterLink } from '@angular/router';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../common/record-compact-row/record-compact-row.component';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [ListPageComponent, ResponsiveButtonComponent, ScoreTableViewComponent, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, RouterLink, ScoreCompactDefDirective, RecordCompactRowComponent],
  selector: 'score-account-list',
  templateUrl: './account-list.component.html'
})
export class AccountListComponent {
  private service = inject(AccountListService);

  /** What the compact row shows of an account: made once for a row. */
  readonly compactRecord = memoizeRow((account: AccountCompactSource): CompactRecord => accountCompactRecord(account, { status: true, link: '/account/' + account['userId'] }));

  readonly columns = createTableColumns(ACCOUNT_TABLE);
  readonly load = (params: HttpParams) => this.service.getAccountsListPage(params);
}
