import { ChangeDetectionStrategy, Component, inject, signal, viewChild } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { SelectionModel } from '@angular/cdk/collections';
import { MAT_DIALOG_DATA, MatDialog, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { forkJoin } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { BusinessContextService } from '../../../context-management/business-context/domain/business-context.service';
import { ReleaseService } from '../../../release-management/domain/release.service';
import { BusinessTermService } from '../../../business-term-management/domain/business-term.service';
import { BieToAssign, BusinessTermListEntry } from '../../../business-term-management/domain/business-term';
import { BusinessTermWhereUsedDialogComponent } from '../../../business-term-management/business-term-where-used-dialog/business-term-where-used-dialog.component';
import { BUSINESS_TERM_TABLE } from '../../../business-term-management/domain/business-term.table';
import { ConfirmDialogService } from '../../../common/confirm-dialog/confirm-dialog.service';
import { createTableColumns, defineTable, ScoreTableViewComponent } from '../../../common/score-table';
import { CompactRecord, memoizeRow } from '../../../common/record-compact-row';
import { businessTermCompactRecord } from '../../../business-term-management/domain/business-term-compact';
import { DialogPageComponent } from '../../../common/dialog-page/dialog-page.component';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../../common/score-table/score-table-view.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../../common/score-table/score-column-def.directive';
import { MatIconButton, MatButton } from '@angular/material/button';
import { MatMenuTrigger, MatMenu, MatMenuItem } from '@angular/material/menu';
import { MatIcon } from '@angular/material/icon';
import { ScoreCompactDefDirective } from '../../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../../common/record-compact-row/record-compact-row.component';
import { MatFormField, MatLabel, MatHint } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { HighlightSearch } from '../../../common/utility';

export interface BieBusinessTermAssignDialogData {
  // The BIE node the term is assigned to. bieType is 'ASBIE' or 'BBIE'; bieId is the asbieId/bbieId.
  bieId: number;
  bieType: string;
  den: string;
  // The library whose branches (releases) the BIEs can be of, to choose from in the search.
  libraryId?: number;
}

const ASSIGN_COLUMN_WIDTHS: Record<string, number | string> = {
  externalReferenceUri: '12%', externalReferenceId: '12%', definition: '28%', lastUpdateTimestamp: 160
};

/**
 * The table of the business term list, with how many BIEs have each term on this component and how many of them have this BIE's business contexts, and a
 * row menu. The terms of the BIEs with the same business contexts as this one come first, and among those that match as
 * well, the most used.
 */
const BIE_BUSINESS_TERM_ASSIGN_TABLE = defineTable({
  ...BUSINESS_TERM_TABLE,
  storageKey: 'TableColumns-BieBusinessTermAssignDialog',
  columns: [
    BUSINESS_TERM_TABLE.columns[0],
    { id: 'relevance', label: 'Prior Use', width: 200, sortable: true },
    // The percentages of the list would leave the two narrow columns too little for their headers in a dialog.
    ...BUSINESS_TERM_TABLE.columns.slice(1).map(column => ({ ...column, width: ASSIGN_COLUMN_WIDTHS[column.id] ?? column.width })),
  ],
  // The BIEs the terms are used in first (branch, business context), then the term itself, and on the next line who changed it and when.
  filters: [
    { type: 'select', key: 'releaseIdList', httpParam: 'releaseIdList', label: 'Branch' },
    { type: 'select', key: 'businessContextIdList', httpParam: 'businessContextIdList', label: 'Business Context', searchable: true },
    ...['externalReferenceUri', 'externalReferenceId', 'definition'].map(key => BUSINESS_TERM_TABLE.filters.find(f => f.key === key)!),
    { ...BUSINESS_TERM_TABLE.filters.find(f => f.key === 'updaterUsernameList')!, lineBreakBefore: true },
    BUSINESS_TERM_TABLE.filters.find(f => f.key === 'updatedDate')!,
  ],
  fixed: [{ id: 'more', position: 'end', width: 40 }],
  defaultSort: [
    { active: 'relevance', direction: 'desc' },
    { active: 'businessTerm', direction: 'asc' }
  ],
});

/**
 * Issue #1754: in-place Business Term assignment from the BIE editor. This is the "pick a term" step lifted from
 * the standalone AssignBusinessTermBtComponent wizard so the user never leaves the editor. The node context
 * arrives via MAT_DIALOG_DATA (no bieIds/bieTypes query-param plumbing and no confirmAsbieBbieListByIdAndType
 * round-trip — the node id is already known). It performs the assign itself (keeping the same uniqueness and
 * uniqueness check as the wizard and closes with {changed:true} so the caller refreshes only that node's
 * Business Term panel — never reloading the whole tree.
 */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DialogPageComponent, ScoreTableViewComponent_1, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, MatIconButton, MatMenuTrigger, MatIcon, ScoreCompactDefDirective, RecordCompactRowComponent, MatMenu, MatMenuItem, MatFormField, MatLabel, MatInput, FormsModule, MatHint, MatButton, DatePipe, HighlightSearch],
  selector: 'score-bie-business-term-assign-dialog',
  styleUrl: './bie-business-term-assign-dialog.component.css',
  templateUrl: './bie-business-term-assign-dialog.component.html'
})
export class BieBusinessTermAssignDialogComponent {
  private businessTermService = inject(BusinessTermService);
  private confirmDialogService = inject(ConfirmDialogService);
  private snackBar = inject(MatSnackBar);
  private dialog = inject(MatDialog);
  private businessContextService = inject(BusinessContextService);
  private releaseService = inject(ReleaseService);
  dialogRef = inject(MatDialogRef<BieBusinessTermAssignDialogComponent>);
  data: BieBusinessTermAssignDialogData = inject(MAT_DIALOG_DATA);

  /** What the compact row shows of a business term: made once for a row. */
  readonly compactRecord = memoizeRow(businessTermCompactRecord);

  readonly columns = createTableColumns(BIE_BUSINESS_TERM_ASSIGN_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<BusinessTermListEntry>>(ScoreTableViewComponent);
  // Multi-select: assign every selected businessTermId to the current BIE.
  selection = new SelectionModel<number>(true, []);

  /** While the terms are being assigned. */
  readonly busy = signal(false);
  biesToAssign: BieToAssign[] = this.biesToAssignOf();
  typeCode = '';
  private readonly primaryIndicator = false;

  /** The business contexts to choose from in the search: all of them. */
  readonly filterOptions = signal<Record<string, { value: string, label: string }[]>>({ releaseIdList: [], businessContextIdList: [] });

  /** The row whose menu is open. */
  contextMenuItem: BusinessTermListEntry;

  /** Asks for how many BIEs have each term on the component of this node. */
  readonly load = (params: HttpParams) => this.businessTermService.getBusinessTermListPage(
    params.set(this.data.bieType === 'ASBIE' ? 'usedOnAsbieId' : 'usedOnBbieId', '' + this.data.bieId));
  readonly rowKey = (row: BusinessTermListEntry) => row.businessTermId;

  private biesToAssignOf(): BieToAssign[] {
    const bie = new BieToAssign();
    bie.bieId = this.data.bieId;
    bie.bieType = this.data.bieType;
    return [bie];
  }

  openWhereUsedDialog(term: BusinessTermListEntry): void {
    this.dialog.open(BusinessTermWhereUsedDialogComponent, {
      width: '960px',
      maxWidth: '90vw',
      maxHeight: '90vh',
      panelClass: 'score-centered-dialog-panel',
      autoFocus: false,
      // What is chosen in the search here (branches and business contexts) is chosen there too.
      data: {
        businessTermId: term.businessTermId, businessTerm: term.businessTerm,
        releaseIds: this.appliedIds('releaseIdList'), businessContextIds: this.appliedIds('businessContextIdList')
      }
    });
  }

  /** The ids chosen in a search field, as the fields show them now. */
  private appliedIds(key: string): number[] {
    const value = this.view().filterValue(key);
    const values: unknown[] = Array.isArray(value) ? value : (typeof value === 'string' && value ? value.split(',') : []);
    return values.map(v => Number(v));
  }

  constructor() {
    if (this.data.libraryId) {
      this.releaseService.getReleaseSummaryListWithCount('business-terms', this.data.libraryId, undefined, { dropEmpty: true }).subscribe(releases => this.filterOptions.update(options => ({
        ...options,
        releaseIdList: releases
          .sort((a, b) => b.releaseNum.localeCompare(a.releaseNum, undefined, { numeric: true }))
          .map(r => ({ value: '' + r.releaseId, label: r.releaseNum }))
      })));
    }
    this.businessContextService.getBusinessContextSummaries().subscribe(businessContexts => this.filterOptions.update(options => ({
      ...options,
      businessContextIdList: businessContexts.map(c => ({ value: '' + c.businessContextId, label: c.name }))
    })));
  }

  isCreateDisabled(): boolean {
    return this.busy() || this.view().loading() || this.selection.selected.length === 0;
  }

  create(): void {
    if (this.isCreateDisabled()) {
      return;
    }
    const businessTermIds = [...this.selection.selected];
    this.busy.set(true);
    this.checkUniqueness(
      businessTermIds,
      () => this.doCreate(businessTermIds),
      () => this.busy.set(false)
    );
  }

  private checkUniqueness(businessTermIds: number[], callbackFn: () => void, doneFn: () => void): void {
    forkJoin(businessTermIds.map(businessTermId =>
      this.businessTermService.checkAssignmentUniqueness(this.data.bieId, this.data.bieType,
        businessTermId, this.typeCode, this.primaryIndicator)
    )).subscribe({
      next: isUniques => {
        if (isUniques.some(isUnique => !isUnique)) {
          doneFn();
          const dialogConfig = this.confirmDialogService.newConfig();
          dialogConfig.data.header = 'Invalid parameters';
          dialogConfig.data.content = [
            'One or more selected business term assignments for the same BIE and type code already exist!'
          ];
          this.confirmDialogService.open(dialogConfig);
          return;
        }
        callbackFn();
      },
      error: () => {
        doneFn();
        this.snackBar.open('Failed to validate the selected business terms.', '', { duration: 5000 });
      }
    });
  }

  private doCreate(businessTermIds: number[]): void {
    forkJoin(businessTermIds.map(businessTermId =>
      this.businessTermService.assignBusinessTermToBie(businessTermId, this.biesToAssign,
        this.primaryIndicator, this.typeCode)
    )).pipe(
      finalize(() => this.busy.set(false))
    ).subscribe({
      next: () => {
        this.snackBar.open(
          businessTermIds.length === 1 ? 'Business term assigned.' : 'Business terms assigned.',
          '', { duration: 3000 });
        this.dialogRef.close({ changed: true });
      },
      error: (err) => {
        const message = (err && err.error && err.error.message)
          ? err.error.message : 'Failed to assign the selected business terms.';
        this.snackBar.open(message, '', { duration: 5000 });
      }
    });
  }

  cancel(): void {
    this.dialogRef.close();
  }
}
