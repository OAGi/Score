import { ChangeDetectionStrategy, Component, inject, OnInit, viewChild } from '@angular/core';
import { faRecycle } from '@fortawesome/free-solid-svg-icons';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { finalize } from 'rxjs/operators';
import { AuthService } from '../../authentication/auth.service';
import { ReuseReport } from '../bie-report/domain/bie-report';
import { BieReportService } from '../bie-report/domain/bie-report.service';
import { BIE_REUSE_REPORT_TABLE } from '../bie-report/bie-report.table';
import { WebPageInfoService } from '../../basis/basis.service';
import { createTableColumns, inMemoryLoad, ScoreTableViewComponent } from '../../common/score-table';
import { CompactRecord, memoizeRow } from '../../common/record-compact-row';
import { reuseCompactRecord } from '../bie-report/domain/reuse-compact';
import { base64Encode } from '../../common/utility';
import { DialogPageComponent } from '../../common/dialog-page/dialog-page.component';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../common/score-table/score-table-view.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { NgStyle } from '@angular/common';
import { MatTooltip } from '@angular/material/tooltip';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../common/record-compact-row/record-compact-row.component';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';

const REUSED_COLUMNS = ['reusedState', 'reusedDen', 'reusedOwner', 'reusedVersion', 'reusedStatus', 'reusedRemark'];

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DialogPageComponent, ScoreTableViewComponent_1, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, NgStyle, MatTooltip, ScoreCompactDefDirective, RecordCompactRowComponent, MatButton, MatIcon],
  selector: 'score-bie-list-dialog',
  styleUrl: './bie-list-dialog.component.css',
  templateUrl: './bie-list-dialog.component.html'
})
export class BieListDialogComponent implements OnInit {
  dialogRef = inject<MatDialogRef<BieListDialogComponent>>(MatDialogRef);
  private service = inject(BieReportService);
  private auth = inject(AuthService);
  webPageInfo = inject(WebPageInfoService);
  data = inject(MAT_DIALOG_DATA);

  faRecycle = faRecycle;

  /** What the compact row shows of the BIE that reuses, and of the BIE that is reused: made once for a row. */
  readonly reusingRecord = memoizeRow((report: ReuseReport) => reuseCompactRecord('reusing', report, this.isAccessibleLeft(report) ? {
    path: '/profile_bie/' + report.reusingTopLevelAsbiepId, queryParams: { q: base64Encode(report.displayPath) }
  } : undefined));
  readonly reusedRecord = memoizeRow((report: ReuseReport) => reuseCompactRecord('reused', report, this.isAccessibleRight(report) ? {
    path: '/profile_bie/' + report.reusedTopLevelAsbiepId
  } : undefined));

  readonly columns = createTableColumns(BIE_REUSE_REPORT_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<ReuseReport>>(ScoreTableViewComponent);
  /** The BIEs that reuse the BIE. */
  rows: ReuseReport[] = [];
  readonly load = inMemoryLoad(BIE_REUSE_REPORT_TABLE, () => this.rows);
  /** The reused BIE is the one of the dialog unless the dialog says to show it. */
  hiddenColumns: string[] = REUSED_COLUMNS;
  loading = false;

  onNoClick(): void {
    this.dialogRef.close();
  }

  ngOnInit() {
    this.hiddenColumns = this.data.showReusedBie ? [] : REUSED_COLUMNS;
    this.loadBieReportList();
  }

  loadBieReportList() {
    this.loading = true;

    this.service.getBieReuseReport(this.data.topLevelAsbiepId).pipe(
      finalize(() => {
        this.loading = false;
      })
    ).subscribe(resp => {
      const excludeTopLevelAsbiepIdList = this.data.excludeTopLevelAsbiepIdList || [];
      this.rows = resp.filter(e => !excludeTopLevelAsbiepIdList.includes(e.reusingTopLevelAsbiepId));
      this.view().reload();
    });
  }

  isAccessibleLeft(report: ReuseReport): boolean {
    return this.auth.getUserToken().username === report.reusingOwner || report.reusingState !== 'WIP';
  }

  isAccessibleRight(report: ReuseReport): boolean {
    return this.auth.getUserToken().username === report.reusedOwner || report.reusedState !== 'WIP';
  }

  getRouteLink(report: ReuseReport): string {
    return '/profile_bie/' + report.reusingTopLevelAsbiepId + '?q=' + base64Encode(report.displayPath);
  }
}
