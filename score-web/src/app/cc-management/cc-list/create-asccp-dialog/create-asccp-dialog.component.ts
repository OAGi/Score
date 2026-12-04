import { ChangeDetectionStrategy, Component, inject, OnInit, signal, viewChild } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { SelectionModel } from '@angular/cdk/collections';
import { ConfirmDialogService } from '../../../common/confirm-dialog/confirm-dialog.service';
import { CcListEntry } from '../../cc-list/domain/cc-list';
import { CcListService } from '../../cc-list/domain/cc-list.service';
import { SemanticGroup, Semantics } from '../../domain/core-component-node';
import { CcListComponent } from '../cc-list.component';
import { TagService } from '../../../tag-management/domain/tag.service';
import { WebPageInfoService } from '../../../basis/basis.service';
import { createTableColumns, defineTable, ScoreTableViewComponent } from '../../../common/score-table';
import { CC_DIALOG_FILTERS as F, CC_WITHOUT_TYPE_TABLE, ccStateOptions, pickableCcStates, withPickableStates } from '../../domain/cc-dialog.table';
import { DialogPageComponent } from '../../../common/dialog-page/dialog-page.component';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../../common/score-table/score-table-view.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../../common/score-table/score-column-def.directive';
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

const CREATE_ASCCP_TABLE = defineTable({
  ...CC_WITHOUT_TYPE_TABLE,
  filters: [F.states, F.definition, F.module, F.deprecated, F.tags, F.owner, F.updater, F.updatedDate],
});

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DialogPageComponent, ScoreTableViewComponent_1, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, NgStyle, RouterLink, MatTooltip, ScoreCompactDefDirective, CcCompactRowComponent, ScoreDetailDefDirective, MatCard, MatCardHeader, MatCardSubtitle, MatCardContent, MatButton, MatIcon, DatePipe, HighlightSearch, SeparatePipe],
  selector: 'score-create-asccp-dialog',
  styleUrl: './create-asccp-dialog.component.css',
  templateUrl: './create-asccp-dialog.component.html'
})
export class CreateAsccpDialogComponent implements OnInit {
  dialogRef = inject<MatDialogRef<CcListComponent>>(MatDialogRef);
  private ccListService = inject(CcListService);
  private tagService = inject(TagService);
  webPageInfo = inject(WebPageInfoService);
  private confirmDialogService = inject(ConfirmDialogService);
  data = inject(MAT_DIALOG_DATA);
  /** A component is picked in the states that a new component may be built on, and none else is offered. */
  private readonly pickable = pickableCcStates(!!this.data.workingRelease);
  private readonly states = ccStateOptions(this.pickable);

  readonly view = viewChild.required<ScoreTableViewComponent<CcListEntry>>(ScoreTableViewComponent);
  readonly columns = createTableColumns(CREATE_ASCCP_TABLE);
  selection = new SelectionModel<CcListEntry>(false, []);
  action: string;

  readonly ready = signal(false);
  readonly extraParams = signal<Record<string, string>>({});
  readonly filterOptions = signal<Record<string, { value: string, label: string }[]>>({ states: this.states, tags: [] });

  readonly load = (params: HttpParams) => this.ccListService.getCcListPage(withPickableStates(params, this.pickable))
    .pipe(selectionClearedOnLoad(() => this.selection));

  ngOnInit() {
    this.action = this.data.action;
    const params: Record<string, string> = {
      libraryId: '' + this.data.libraryId,
      releaseId: '' + (this.data.releaseId || 0),
      types: 'acc',
      componentTypes: [Semantics, SemanticGroup].map(e => e.value).join(',')
    };
    if (this.data.excludes?.length > 0) {
      params['excludes'] = this.data.excludes.join(',');
    }
    this.extraParams.set(params);

    this.tagService.getTags().subscribe(tags => {
      this.filterOptions.set({ states: this.states, tags: tags.map(e => ({ value: e.name, label: e.name })) });
      this.ready.set(true);
    });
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
            this.dialogRef.close({
              manifestId: this.selection.selected[0].manifestId,
              objectClassTerm: this.selection.selected[0].name
            });
          }
        });
    } else {
      this.dialogRef.close({
        manifestId: this.selection.selected[0].manifestId,
        objectClassTerm: this.selection.selected[0].name
      });
    }
  }
}
