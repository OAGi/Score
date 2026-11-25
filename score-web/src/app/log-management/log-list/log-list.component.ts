import {ChangeDetectionStrategy, Component, inject} from '@angular/core';
import {SelectionModel} from '@angular/cdk/collections';
import {HttpParams} from '@angular/common/http';
import {MatDialog} from '@angular/material/dialog';
import {ActivatedRoute} from '@angular/router';
import {Log} from '../domain/log';
import {LogService} from '../domain/log.service';
import {LogCompareDialogComponent} from '../log-compare-dialog/log-compare-dialog.component';
import {createTableColumns, defineTable} from '../../common/score-table';
import {CompactRecord, memoizeRow} from '../../common/record-compact-row';
import { ListPageComponent } from '../../common/list-page/list-page.component';
import {MatButton} from '@angular/material/button';
import {MatIcon} from '@angular/material/icon';
import {MatTooltip} from '@angular/material/tooltip';
import { ScoreTableViewComponent } from '../../common/score-table/score-table-view.component';
import {MatColumnDef, MatCellDef, MatCell} from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import {MatCheckbox} from '@angular/material/checkbox';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../common/record-compact-row/record-compact-row.component';
import { DateAgoPipe } from '../../common/utility';

const LOG_TABLE = defineTable({
  storageKey: 'TableColumns-LogPage',
  columns: [
    {id: 'commit', label: 'Commit', width: 200, sortable: true},
    {id: 'revisionNum', label: 'Revision', width: 100, sortable: true},
    {id: 'revisionAction', label: 'Action', width: 0, sortable: true},
    {id: 'loginId', label: 'Actor', width: 140, sortable: true},
    {id: 'creationTimestamp', label: 'Created At', header: 'Created at', width: 160, sortable: true},
  ],
  fixed: [{id: 'check', position: 'start', header: 'Compare'}],
  sortParam: 'sortActive',
  defaultSort: {active: 'creationTimestamp', direction: 'desc'},
});

@Component({
    selector: 'score-log-list',
    templateUrl: './log-list.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    styleUrls: ['./log-list.component.css'],
    imports: [
        ListPageComponent,
        MatButton,
        MatIcon,
        MatTooltip,
        ScoreTableViewComponent,
        MatColumnDef,
        ScoreColumnDefDirective,
        MatCellDef,
        ScoreCellDefDirective,
        MatCell,
        ScoreCellDirective,
        MatCheckbox,
        ScoreCompactDefDirective,
        RecordCompactRowComponent,
        DateAgoPipe,
    ],
})
export class LogListComponent {
  private service = inject(LogService);
  private dialog = inject(MatDialog);
  private route = inject(ActivatedRoute);

  /** What the compact row shows of a revision: made once for a row. The box to compare it stays beside it. */
  readonly compactRecord = memoizeRow((log: Log): CompactRecord => ({
    badges: [{text: this.logAction(log)}],
    title: 'Revision ' + log.revisionNum,
    subtitle: log.hash?.substring(0, 8),
    updated: {when: log.timestamp, by: log.loginId, label: 'Created'}
  }));

  readonly columns = createTableColumns(LOG_TABLE);
  /** The two revisions to compare. */
  selection = new SelectionModel<number>(true, []);

  readonly load = (params: HttpParams) => this.service.getRevisions(this.route.snapshot.paramMap.get('reference'), params);

  isSelected(elem: Log): boolean {
    return this.selection.isSelected(elem.logId);
  }

  toggle(elem: Log) {
    if (!this.isSelected(elem)) {
      if (this.selection.selected.length > 1) {
        this.selection.deselect(this.selection.selected[0]);
      }
    }
    this.selection.toggle(elem.logId);
  }

  openCompareDialog() {
    if (this.selection.selected.length !== 2) {
      return false;
    }
    let before;
    let after;
    if (this.selection.selected[0] > this.selection.selected[1]) {
      before = this.selection.selected[1];
      after = this.selection.selected[0];
    } else {
      before = this.selection.selected[0];
      after = this.selection.selected[1];
    }
    this.dialog.open(LogCompareDialogComponent, {
      data: {
        before,
        after
      },
      width: '100%',
      maxWidth: '100%'
    });
  }

  logAction(log: Log) {
    if (log.logAction === 'Revised' && !log.developer) {
      return 'Amended';
    }
    return log.logAction;
  }
}
