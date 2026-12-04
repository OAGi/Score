import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { TenantListService } from '../domain/tenant-list.service';
import { createTableColumns, defineTable } from '../../common/score-table';
import { CompactRecord, memoizeRow } from '../../common/record-compact-row';
import { ListPageComponent } from '../../common/list-page/list-page.component';
import { ResponsiveButtonComponent } from '../../common/responsive-button/responsive-button.component';
import { ScoreTableViewComponent } from '../../common/score-table/score-table-view.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { RouterLink } from '@angular/router';
import { MatButton } from '@angular/material/button';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../common/record-compact-row/record-compact-row.component';

export const TENANT_TABLE = defineTable({
  storageKey: 'TableColumns-TenantPage',
  columns: [
    { id: 'name', label: 'Tenant Name', width: 0, sortable: true },
    { id: 'users', label: 'Users', width: 400 },
    { id: 'businessContexts', label: 'Business Contexts', width: 400 },
  ],
  defaultSort: { active: 'name', direction: 'asc' },
  search: { key: 'name', placeholder: 'Search by Name' },
});

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [ListPageComponent, ResponsiveButtonComponent, ScoreTableViewComponent, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, RouterLink, MatButton, ScoreCompactDefDirective, RecordCompactRowComponent],
  selector: 'score-tenant-list',
  templateUrl: './tenant-list.component.html'
})
export class TenantListComponent {
  private service = inject(TenantListService);

  /** What the compact row shows of a tenant: made once for a row. */
  readonly compactRecord = memoizeRow((tenant: { tenantId: number; name: string }): CompactRecord => ({
    title: tenant.name,
    link: '/tenant/' + tenant.tenantId
  }));

  readonly columns = createTableColumns(TENANT_TABLE);
  readonly load = (params: HttpParams) => this.service.getTenants(params);
}
