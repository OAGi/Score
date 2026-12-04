import { afterNextRender, ChangeDetectionStrategy, Component, inject, signal, viewChild } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { SelectionModel } from '@angular/cdk/collections';
import { MAT_DIALOG_DATA, MatDialogRef, MatDialogClose } from '@angular/material/dialog';
import { BieListEntry } from '../../bie-list/domain/bie-list';
import { BieListService } from '../../bie-list/domain/bie-list.service';
import { bieLinkQuery, BIE_FILTERS as F, BIE_TABLE } from '../../bie-list/domain/bie.table';
import { WebPageInfoService } from '../../../basis/basis.service';
import { createTableColumns, defineTable, ScoreTableViewComponent } from '../../../common/score-table';
import { DialogPageComponent } from '../../../common/dialog-page/dialog-page.component';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../../common/score-table/score-table-view.component';
import { BranchSelectorComponent } from '../../../common/branch-selector/branch-selector.component';
import { MatDivider } from '@angular/material/list';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../../common/score-table/score-column-def.directive';
import { NgStyle, DatePipe } from '@angular/common';
import { MatTooltip } from '@angular/material/tooltip';
import { RouterLink } from '@angular/router';
import { ScoreCompactDefDirective } from '../../../common/score-table/score-compact-def.directive';
import { BieCompactRowComponent } from '../../bie-compact-row/bie-compact-row.component';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { PastTensePipe } from '../../../common/utility';

const PICKER_TABLE = defineTable({
  ...BIE_TABLE,
  filters: [F.states, F.businessContext, F.version, F.remark, F.owner, F.updater, F.updatedDate,
    // The release is locked to the one that the caller gives: it is part of the query.
    F.releaseIds],
});

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DialogPageComponent, ScoreTableViewComponent_1, BranchSelectorComponent, MatDivider, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, NgStyle, MatTooltip, RouterLink, ScoreCompactDefDirective, BieCompactRowComponent, MatButton, MatIcon, MatDialogClose, DatePipe, PastTensePipe],
  selector: 'score-pagination-response-dialog',
  styleUrl: './pagination-response-dialog.component.css',
  templateUrl: './pagination-response-dialog.component.html'
})
export class PaginationResponseDialogComponent {
  dialogRef = inject<MatDialogRef<PaginationResponseDialogComponent>>(MatDialogRef);
  private bieListService = inject(BieListService);
  webPageInfo = inject(WebPageInfoService);
  data = inject(MAT_DIALOG_DATA);

  readonly columns = createTableColumns(PICKER_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<BieListEntry>>(ScoreTableViewComponent);
  selection = new SelectionModel<number>(false, []);

  readonly ready = signal(false);
  /** Locked to a library, and to the BIEs that the user can view. */
  readonly extraParams = signal<Record<string, string>>({ libraryId: '' + this.data.library?.libraryId, access: 'CanView' });
  release = this.data.release;

  readonly load = (params: HttpParams) => this.bieListService.getBieListPage(params);
  readonly rowKey = (row: BieListEntry) => row.topLevelAsbiepId;

  constructor() {
    afterNextRender(() => {
      // The search is of the well-known BIE, and cannot be changed.
      this.view().setFilter('den', 'Pagination Response. Pagination Response');
      this.view().setFilter('releaseIds', ['' + this.release.releaseId]);
      this.ready.set(true);
    });
  }

  /** The search part of a link to the list that shows the BIE. */
  linkQuery(extras: { [key: string]: any }): string {
    return bieLinkQuery(PICKER_TABLE, this.view().query, extras);
  }

  onNoClick(): void {
    this.dialogRef.close();
  }

  isDisabled() {
    return this.selection.selected.length === 0;
  }
}
