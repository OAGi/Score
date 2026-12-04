import { afterNextRender, ChangeDetectionStrategy, Component, inject, signal, viewChild } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { SelectionModel } from '@angular/cdk/collections';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, ParamMap, Router } from '@angular/router';
import { forkJoin } from 'rxjs';
import { map } from 'rxjs/operators';
import { BusinessTermService } from '../domain/business-term.service';
import { BieToAssign, BusinessTermListEntry, PostAssignBusinessTerm } from '../domain/business-term';
import { BUSINESS_TERM_TABLE } from '../domain/business-term.table';
import { ConfirmDialogService } from '../../common/confirm-dialog/confirm-dialog.service';
import { base64Decode, HighlightSearch } from '../../common/utility';
import { createTableColumns, ScoreTableViewComponent } from '../../common/score-table';
import { selectionClearedOnLoad } from '../../common/score-table/selection-cleared-on-load';
import { CompactRecord, memoizeRow } from '../../common/record-compact-row';
import { businessTermCompactRecord } from '../domain/business-term-compact';
import { ListPageComponent } from '../../common/list-page/list-page.component';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../common/score-table/score-table-view.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../common/record-compact-row/record-compact-row.component';
import { MatCard, MatCardContent } from '@angular/material/card';
import { MatFormField, MatLabel, MatHint } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { FormsModule } from '@angular/forms';
import { MatCheckbox } from '@angular/material/checkbox';
import { MatButton } from '@angular/material/button';
import { DatePipe } from '@angular/common';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [ListPageComponent, ScoreTableViewComponent_1, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, ScoreCompactDefDirective, RecordCompactRowComponent, MatCard, MatCardContent, MatFormField, MatLabel, MatInput, FormsModule, MatHint, MatCheckbox, MatButton, DatePipe, HighlightSearch],
  selector: 'score-assign-business-term',
  styleUrl: './assign-business-term-bt.component.css',
  templateUrl: './assign-business-term-bt.component.html'
})
export class AssignBusinessTermBtComponent {
  private businessTermService = inject(BusinessTermService);
  private confirmDialogService = inject(ConfirmDialogService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);
  private snackBar = inject(MatSnackBar);

  title = 'Assign Business Term';
  subtitle = 'Select Business Term';

  /** What the compact row shows of a business term: made once for a row. */
  readonly compactRecord = memoizeRow(businessTermCompactRecord);

  readonly columns = createTableColumns(BUSINESS_TERM_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<BusinessTermListEntry>>(ScoreTableViewComponent);
  /** One term at a time: the assign endpoint takes one business term. */
  selection = new SelectionModel<number>(false, []);

  postAssignBtObj = new PostAssignBusinessTerm();

  /** The list waits for the BIEs that the terms are assigned to. */
  readonly ready = signal(false);
  /** While the BIEs are being checked. */
  readonly busy = signal(false);

  readonly load = (params: HttpParams) => this.businessTermService.getBusinessTermListPage(params)
    .pipe(selectionClearedOnLoad(() => this.selection));
  readonly rowKey = (row: BusinessTermListEntry) => row.businessTermId;

  constructor() {
    afterNextRender(() => this.start());
  }

  private start() {
    const params: ParamMap = this.route.snapshot.queryParamMap;
    const bieIds = this.extractArrayParam(params, 'bieIds');
    const bieTypes = this.extractArrayParam(params, 'bieTypes');
    if (bieIds.length !== bieTypes.length) {
      this.router.navigateByUrl('/business_term_management/assign_business_term/create');
    }
    const bies: BieToAssign[] = bieIds.map((value, index) => {
      const bie = new BieToAssign();
      bie.bieId = Number(value);
      bie.bieType = bieTypes[index];
      return bie;
    });
    this.busy.set(true);
    this.businessTermService.confirmAsbieBbieListByIdAndType(bies).subscribe(resp => {
      this.busy.set(false);
      if (!resp) {
        this.router.navigateByUrl('/business_term_management/assign_business_term/create');
      } else {
        this.postAssignBtObj.biesToAssign = resp.map(e => {
          const bie = new BieToAssign();
          bie.bieId = e.bieId;
          bie.bieType = e.type;
          return bie;
        });
        this.ready.set(true);
      }
    }, err => {
      this.busy.set(false);
      console.error(err);
    });
  }

  private extractArrayParam(params: ParamMap, paramName: string) {
    let str = params.get(paramName);
    if (!str) {
      const q = (this.route.snapshot.queryParamMap) ? this.route.snapshot.queryParamMap.get('q') : undefined;
      const httpParams = (q) ? new HttpParams({ fromString: base64Decode(q) }) : new HttpParams();
      str = httpParams.get(paramName);
    }
    // #1752 - M7: guard against a missing param (null) — split() would throw a TypeError otherwise,
    // breaking step 2 of the assign wizard when navigated without bieIds/bieTypes.
    if (!str) {
      return [];
    }
    return str.split(',');
  }

  create() {
    this.checkUniqueness(this.postAssignBtObj, (_) => {
      if (this.postAssignBtObj.primaryIndicator) {
        forkJoin(this.postAssignBtObj.biesToAssign
          .map(bie => (
            this.businessTermService.findIfPrimaryExist(bie.bieId, bie.bieType,
              this.postAssignBtObj.primaryIndicator)
              .pipe(map(resp => (resp && resp.length > 0))
              ))))
          .subscribe((ifPrimaries: boolean[]) => {
            if (ifPrimaries.filter(ifPrimary => ifPrimary === true).length > 0) {
              const dialogConfig = this.confirmDialogService.newConfig();
              dialogConfig.data.header = 'Overwrite previous preferred business terms?';
              dialogConfig.data.content = [
                'The preferred business term already exists for ' +
                ((this.postAssignBtObj.biesToAssign.length === 1) ? 'the selected BIE.' : 'some of the selected BIEs.') +
                ' Are you sure you want to proceed and overwrite the previous preferred business term assignment?'
              ];
              dialogConfig.data.action = 'Create';
              this.confirmDialogService.open(dialogConfig).afterClosed()
                .subscribe(result => {
                  if (result) {
                    this.doCreate();
                  }
                });
            } else {
              this.doCreate();
            }
          });
      } else {
        this.doCreate();
      }
    });
  }

  doCreate() {
    const businessTerm = this.selection.selected[0];

    this.businessTermService.assignBusinessTermToBie(businessTerm, this.postAssignBtObj.biesToAssign,
      this.postAssignBtObj.primaryIndicator, this.postAssignBtObj.typeCode)
      .subscribe(resp => {
        this.snackBar.open('Created', '', {
          duration: 3000,
        });
        // #1753 - M1 (#1374): after Create, scope the assignment list to the BIE just assigned
        // (only meaningful when a single BIE was targeted; the list reads bieId/bieType).
        const bies = this.postAssignBtObj.biesToAssign;
        if (bies && bies.length === 1) {
          this.router.navigate(['/business_term_management/assign_business_term'],
            { queryParams: { bieId: bies[0].bieId, bieType: bies[0].bieType } });
        } else {
          this.router.navigateByUrl('/business_term_management/assign_business_term');
        }
      });
  }

  back() {
    this.router.navigateByUrl('/business_term_management/assign_business_term/create');
  }

  isCreateDisabled() {
    return (this.selection.selected.length === 0);
  }

  checkUniqueness(_postAssignBusinessTerm: PostAssignBusinessTerm, callbackFn?) {
    forkJoin(_postAssignBusinessTerm.biesToAssign
        .map(bie => (
          this.businessTermService.checkAssignmentUniqueness(bie.bieId, bie.bieType,
              this.selection.selected[0], _postAssignBusinessTerm.typeCode, _postAssignBusinessTerm.primaryIndicator)
        )))
        .subscribe((ifUniques: boolean[]) => {
          if (ifUniques.filter(isUnique => !isUnique).length > 0) {
            this.openDialogDisabledAssignment();
            return;
          }
          return callbackFn && callbackFn(_postAssignBusinessTerm);
        });
  }

  openDialogDisabledAssignment() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Invalid parameters';
    dialogConfig.data.content = [
      'Another business term assignment for the same BIE and type code already exists!'
    ];

    this.confirmDialogService.open(dialogConfig).afterClosed().subscribe(_ => {});
  }

}
