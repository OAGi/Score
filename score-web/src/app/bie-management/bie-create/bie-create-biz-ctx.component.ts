import { ChangeDetectionStrategy, Component, inject, viewChild } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { SelectionModel } from '@angular/cdk/collections';
import { Router } from '@angular/router';
import { BusinessContextService } from '../../context-management/business-context/domain/business-context.service';
import { BusinessContextListEntry } from '../../context-management/business-context/domain/business-context';
import { BUSINESS_CONTEXT_TABLE } from '../../context-management/business-context/domain/business-context.table';
import { AuthService } from '../../authentication/auth.service';
import { createTableColumns, defineTable, ScoreTableViewComponent } from '../../common/score-table';
import { CompactRecord, memoizeRow } from '../../common/record-compact-row';
import { businessContextCompactRecord } from '../../context-management/business-context/domain/business-context-compact';
import { ListPageComponent } from '../../common/list-page/list-page.component';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../common/score-table/score-table-view.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../common/record-compact-row/record-compact-row.component';
import { MatButton } from '@angular/material/button';
import { TranslatePipe } from '@ngx-translate/core';
import { DatePipe } from '@angular/common';

const BIZ_CTX_TABLE = defineTable({
  ...BUSINESS_CONTEXT_TABLE,
  defaultSort: { active: 'name', direction: 'asc' },
});

/** In the multi-tenant mode, the business contexts have a tenant column, and their own column settings. */
const BIZ_CTX_WITH_TENANT_TABLE = defineTable({
  ...BIZ_CTX_TABLE,
  storageKey: 'TableColumns-BusinessContextWithTenantPage',
  columns: [
    { id: 'name', label: 'Name', width: 0, sortable: true },
    { id: 'tenant', label: 'Tenant', width: 400, sortable: true },
    { id: 'lastUpdateTimestamp', label: 'Updated On', header: 'Updated on', width: 160, sortable: true },
  ],
});

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [ListPageComponent, ScoreTableViewComponent_1, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, ScoreCompactDefDirective, RecordCompactRowComponent, MatButton, TranslatePipe, DatePipe],
  selector: 'score-bie-create',
  styleUrl: './bie-create-biz-ctx.component.css',
  templateUrl: './bie-create-biz-ctx.component.html'
})
export class BieCreateBizCtxComponent {
  private bizCtxService = inject(BusinessContextService);
  private auth = inject(AuthService);
  private router = inject(Router);

  title = 'Create BIE';
  subtitle = 'Select Business Contexts';

  /** What the compact row shows of a business context: made once for a row. */
  readonly compactRecord = memoizeRow((context: BusinessContextListEntry): CompactRecord =>
    businessContextCompactRecord(context, { tenant: this.isTenantEnabled }));

  readonly columns = createTableColumns(this.isTenantEnabled ? BIZ_CTX_WITH_TENANT_TABLE : BIZ_CTX_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<BusinessContextListEntry>>(ScoreTableViewComponent);
  selection = new SelectionModel<number>(true, []);

  /** In the multi-tenant mode, only the business contexts of the BIEs that can be edited. */
  readonly extraParams: Record<string, string> = this.isTenantEnabled ? { isBieEditing: 'true' } : {};

  readonly load = (params: HttpParams) => this.bizCtxService.getBusinessContextListPage(params);
  readonly rowKey = (row: BusinessContextListEntry) => row.businessContextId;

  next() {
    const selectedBizCtxIds = this.selection.selected.join(',');
    this.router.navigate(['/profile_bie/create/asccp'], { queryParams: { businessContextIdList: selectedBizCtxIds } });
  }

  get isTenantEnabled(): boolean {
    const userToken = this.auth.getUserToken();
    return userToken.tenant.enabled;
  }

}
