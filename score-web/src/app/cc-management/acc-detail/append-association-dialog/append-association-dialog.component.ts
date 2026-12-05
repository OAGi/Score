import { afterNextRender, ChangeDetectionStrategy, Component, inject, OnInit, signal, viewChild } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { SelectionModel } from '@angular/cdk/collections';
import { ConfirmDialogService } from '../../../common/confirm-dialog/confirm-dialog.service';
import { CcListEntry } from '../../cc-list/domain/cc-list';
import { CcListService } from '../../cc-list/domain/cc-list.service';
import { WebPageInfoService } from '../../../basis/basis.service';
import { createTableColumns, defineTable, ScoreTableViewComponent } from '../../../common/score-table';
import { CC_DIALOG_FILTERS as F, CC_WITH_TYPE_TABLE, ccStateOptions, pickableCcStates, withPickableStates } from '../../domain/cc-dialog.table';
import { DialogPageComponent } from '../../../common/dialog-page/dialog-page.component';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../../common/score-table/score-table-view.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../../common/score-table/score-column-def.directive';
import { MatChipSet, MatChip } from '@angular/material/chips';
import { NgStyle, DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatTooltip } from '@angular/material/tooltip';
import { ScoreCompactDefDirective } from '../../../common/score-table/score-compact-def.directive';
import { CcCompactRowComponent } from '../../cc-compact-row/cc-compact-row.component';
import { ScoreDetailDefDirective } from '../../../common/score-table/score-detail-def.directive';
import { MatCard, MatCardHeader, MatCardSubtitle, MatCardContent } from '@angular/material/card';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { HighlightSearch, SeparatePipe } from '../../../common/utility';
import { selectionClearedOnLoad } from '../../../common/score-table/selection-cleared-on-load';

const APPEND_ASSOCIATION_TABLE = defineTable({
  ...CC_WITH_TYPE_TABLE,
  filters: [{ type: 'select', key: 'types', label: 'Type' }, F.states, F.definition, F.module, F.deprecated, F.owner, F.updater, F.updatedDate],
});

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DialogPageComponent, ScoreTableViewComponent_1, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, MatChipSet, MatChip, NgStyle, RouterLink, MatTooltip, ScoreCompactDefDirective, CcCompactRowComponent, ScoreDetailDefDirective, MatCard, MatCardHeader, MatCardSubtitle, MatCardContent, MatButton, MatIcon, DatePipe, HighlightSearch, SeparatePipe],
  selector: 'score-append-association-dialog',
  styleUrl: './append-association-dialog.component.css',
  templateUrl: './append-association-dialog.component.html'
})
export class AppendAssociationDialogComponent implements OnInit {
  dialogRef = inject<MatDialogRef<AppendAssociationDialogComponent>>(MatDialogRef);
  private ccListService = inject(CcListService);
  webPageInfo = inject(WebPageInfoService);
  private confirmDialogService = inject(ConfirmDialogService);
  data = inject(MAT_DIALOG_DATA);
  /** A component is picked in the states that a new component may be built on, and none else is offered. */
  private readonly pickable = pickableCcStates(!!this.data.workingRelease);
  private readonly states = ccStateOptions(this.pickable);

  readonly view = viewChild.required<ScoreTableViewComponent<CcListEntry>>(ScoreTableViewComponent);
  selection = new SelectionModel<CcListEntry>(false, []);

  readonly ready = signal(false);
  readonly extraParams = signal<Record<string, string>>({});
  readonly filterOptions = signal<Record<string, { value: string, label: string }[]>>({ states: this.states });

  readonly load = (params: HttpParams) => this.ccListService.getCcListPage(
    // Without a type chosen, every type that can be appended is asked for.
    withPickableStates(params.has('types') ? params : params.set('types', this.typeList.map(e => e.toLowerCase()).join(',')), this.pickable))
    .pipe(selectionClearedOnLoad(() => this.selection));
  readonly columns = createTableColumns(APPEND_ASSOCIATION_TABLE);
  typeList: string[] = ['ASCCP', 'BCCP'];
  action: string;

  constructor() {
    this.action = this.data.action;
    if (this.data.isGlobal) {
      this.typeList = ['BCCP'];
    }
    afterNextRender(() => {
      // Every type that can be appended, to begin with.
      this.view().setFilter('types', this.typeList.map(e => e.toLowerCase()));
      this.ready.set(true);
    });
  }

  ngOnInit() {
    const params: Record<string, string> = {
      libraryId: '' + this.data.libraryId,
      releaseId: '' + (this.data.releaseId || 0)
    };
    if (this.data.excludes?.length > 0) {
      params['excludes'] = this.data.excludes.join(',');
    }
    this.extraParams.set(params);
    this.filterOptions.set({ states: this.states, types: this.typeList.map(e => ({ value: e.toLowerCase(), label: e })) });
  }

  onNoClick(): void {
    this.dialogRef.close();
  }

  onClick(): void {
    if (this.selection.selected.length === 0) {
      return;
    }
    if (this.selection.selected[0].deprecated) {
      const dialogConfig = this.confirmDialogService.newConfig();
      dialogConfig.data.header = 'Confirmation required';
      dialogConfig.data.content = ['The selected component is deprecated', 'Are you sure you want to proceed with it?'];
      dialogConfig.data.action = 'Proceed anyway';

      this.confirmDialogService.open(dialogConfig).beforeClosed()
        .subscribe(result => {
          if (result) {
            this.dialogRef.close(this.selection.selected[0]);
          }
        });
    } else {
      this.dialogRef.close(this.selection.selected[0]);
    }
  }

  getRouterLink(ccList: CcListEntry) {
    switch (ccList.type.toUpperCase()) {
      case 'ASCCP':
        return 'core_component/asccp/' + ccList.manifestId;

      case 'BCCP':
        return 'core_component/bccp/' + ccList.manifestId;

      default:
        return window.location.pathname;
    }
  }
}
