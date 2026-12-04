import { ChangeDetectionStrategy, Component, inject, OnInit, viewChild } from '@angular/core';
import { faRecycle } from '@fortawesome/free-solid-svg-icons';
import { AuthService } from '../../authentication/auth.service';
import { base64Encode } from '../../common/utility';
import { BieReportService } from './domain/bie-report.service';
import { ReuseReport } from './domain/bie-report';
import { saveAs } from 'file-saver';
import { WebPageInfoService } from '../../basis/basis.service';
import { BIE_REUSE_REPORT_TABLE } from './bie-report.table';
import { createTableColumns, inMemoryLoad, ScoreTableViewComponent } from '../../common/score-table';
import { CompactRecord, memoizeRow } from '../../common/record-compact-row';
import { reuseCompactRecord } from './domain/reuse-compact';
import { DetailPageComponent } from '../../common/detail-page/detail-page.component';
import { MatButton } from '@angular/material/button';
import { MatCard } from '@angular/material/card';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../common/score-table/score-table-view.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { NgStyle } from '@angular/common';
import { MatTooltip } from '@angular/material/tooltip';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../common/record-compact-row/record-compact-row.component';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, MatButton, MatCard, ScoreTableViewComponent_1, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, NgStyle, MatTooltip, ScoreCompactDefDirective, RecordCompactRowComponent],
  selector: 'score-bie-report',
  styleUrl: './bie-report.component.css',
  templateUrl: './bie-report.component.html'
})
export class BieReportComponent implements OnInit {
  private service = inject(BieReportService);
  private auth = inject(AuthService);
  webPageInfo = inject(WebPageInfoService);

  faRecycle = faRecycle;
  title = 'Reuse Report';

  /** What the compact row shows of the BIE that reuses, and of the BIE that is reused: made once for a row. */
  readonly reusingRecord = memoizeRow((report: ReuseReport) => reuseCompactRecord('reusing', report, this.isAccessibleLeft(report) ? {
    path: '/profile_bie/' + report.reusingTopLevelAsbiepId, queryParams: { q: base64Encode(report.displayPath) }
  } : undefined));
  readonly reusedRecord = memoizeRow((report: ReuseReport) => reuseCompactRecord('reused', report, this.isAccessibleRight(report) ? {
    path: '/profile_bie/' + report.reusedTopLevelAsbiepId
  } : undefined));

  readonly columns = createTableColumns(BIE_REUSE_REPORT_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<ReuseReport>>(ScoreTableViewComponent);

  /** The report: the BIEs that reuse BIEs. */
  rows: ReuseReport[] = [];
  readonly load = inMemoryLoad(BIE_REUSE_REPORT_TABLE, () => this.rows);
  loading = false;

  ngOnInit() {
    this.loading = true;

    this.service.getBieReuseReport().subscribe(resp => {
      this.rows = resp;
      this.loading = false;
      this.view().reload();
    }, error => {
      this.loading = false;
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

  convertToCsv(): string {
    return [
      [ 'Release', 'State', 'Guid', 'PropertyTerm', 'Path', 'Owner', 'Version', 'Status',
        'ReusedState', 'ReusedGuid', 'ReusedPropertyTerm', 'ReusedOwner', 'ReusedVersion', 'ReusedStatus', ],
      ...this.rows.map(e => [
        e.releaseNum, e.reusingState, e.reusingGuid, e.reusingPropertyTerm,
        e.displayPath, e.reusingOwner, e.reusingVersion, e.reusingStatus,

        e.reusedState, e.reusedGuid, e.reusedPropertyTerm,
        e.reusedOwner, e.reusedVersion, e.reusedStatus, ])
    ].map(e => e.map(value => this.toCsvCell(value)).join(',')).join('\n');
  }

  private toCsvCell(value: unknown): string {
    const text = value === null || value === undefined ? '' : String(value);
    return `"${text.replace(/"/g, '""')}"`;
  }

  download() {
    const blob = new Blob([this.convertToCsv()], { type: 'application/csv' });
    saveAs(blob, 'reuse-report.csv');
  }
}
