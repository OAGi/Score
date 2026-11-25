import { Component, OnInit, ViewChild, inject, ChangeDetectionStrategy } from '@angular/core';
import {Location} from '@angular/common';
import {ActivatedRoute, Router} from '@angular/router';
import {BusinessTermService} from '../domain/business-term.service';
import {MatDialog} from '@angular/material/dialog';
import {MatPaginator} from '@angular/material/paginator';
import {MatSnackBar} from '@angular/material/snack-bar';
import {MatSort} from '@angular/material/sort';
import {hashCode, openExternalUrl} from '../../common/utility';
import {ConfirmDialogService} from '../../common/confirm-dialog/confirm-dialog.service';
import {AssignedBusinessTermDetails} from '../domain/business-term';
import {Title} from '@angular/platform-browser';
import {setAppTitleIfPresent} from '../../common/app-title.strategy';
import { DetailPageComponent } from '../../common/detail-page/detail-page.component';
import { DetailCardComponent } from '../../common/detail-card/detail-card.component';
import {MatFormField, MatLabel, MatHint} from '@angular/material/form-field';
import {MatInput} from '@angular/material/input';
import { FormsModule } from '@angular/forms';
import {MatIconButton, MatButton} from '@angular/material/button';
import {MatIconButtonSizesModule} from 'mat-icon-button-sizes';
import {MatIcon} from '@angular/material/icon';
import {MatCheckbox} from '@angular/material/checkbox';

@Component({
    selector: 'score-business-term-detail',
    templateUrl: './assigned-business-term-detail.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    styleUrls: ['./assigned-business-term-detail.component.css'],
    imports: [DetailPageComponent, DetailCardComponent, MatFormField, MatLabel, MatInput, FormsModule, MatIconButton, MatIconButtonSizesModule, MatIcon, MatHint, MatCheckbox, MatButton]
})
export class AssignedBusinessTermDetailComponent implements OnInit {
  private service = inject(BusinessTermService);
  private location = inject(Location);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private snackBar = inject(MatSnackBar);
  private dialog = inject(MatDialog);
  private confirmDialogService = inject(ConfirmDialogService);
  private titleService = inject(Title);

  title = 'Edit Business Term Assignment';
  assignedBusinessTerm: AssignedBusinessTermDetails;
  hashCode;

  @ViewChild(MatSort, {static: true}) sort: MatSort;
  @ViewChild(MatPaginator, {static: true}) paginator: MatPaginator;

  ngOnInit() {
    this.assignedBusinessTerm = new AssignedBusinessTermDetails();
    const assignedBusinessTermId = this.route.snapshot.queryParams.id;
    const bieType = this.route.snapshot.queryParams.type;
    if (!assignedBusinessTermId || !bieType) {
      // The assignment is looked up by its type and id in the query, as the list links it.
      this.redirectToAssignedBusinessTermList();
      return;
    }
    this.service.getAssignedBusinessTerm(bieType, assignedBusinessTermId).subscribe(assignedBusinessTerm => {
      if (!assignedBusinessTerm) {
        this.redirectToAssignedBusinessTermList();
        return;
      }

      this.assignedBusinessTerm = assignedBusinessTerm;
      setAppTitleIfPresent(this.titleService, this.assignedBusinessTerm.businessTerm, 'Business Term Assignment');
      this.hashCode = hashCode(this.assignedBusinessTerm);
    }, err => {
      // A type the server does not know is answered with 400, as an id that is not a number is with 404.
      if (err.status === 404 || err.status === 400) {
        this.redirectToAssignedBusinessTermList();
        return;
      }

      const errorMessage = (err.status === 403) ?
        'You do not have access permission.' : 'Something\'s wrong.';
      this.snackBar.open(errorMessage, '', {
        duration: 3000,
      });
      this.router.navigateByUrl('/business_term_management/assign_business_term');
    });
  }

  private redirectToAssignedBusinessTermList() {
    this.snackBar.open('The requested business term assignment is unavailable.', '', {
      duration: 3000,
    });
    this.router.navigateByUrl('/business_term_management/assign_business_term');
  }

  isChanged() {
    return this.hashCode !== hashCode(this.assignedBusinessTerm);
  }

  isDisabled() {
    return (this.assignedBusinessTerm.assignedBizTermId === undefined || !this.assignedBusinessTerm.assignedBizTermId) ||
      (this.assignedBusinessTerm.bieType !== 'ASBIE' && this.assignedBusinessTerm.bieType !== 'BBIE') ||
      (this.assignedBusinessTerm.primaryIndicator === undefined) ||
      (this.assignedBusinessTerm.typeCode === undefined || this.assignedBusinessTerm.typeCode === '');
  }

  back() {
    this.location.back();
  }

  update() {
    this.checkUniqueness(this.assignedBusinessTerm, (_) => {
        this.checkIfPrimaryWillBeOverwrittenAndDoUpdate(this.assignedBusinessTerm);
    });
  }

  checkUniqueness(_assignedBusinessTerm: AssignedBusinessTermDetails, callbackFn?) {
    this.service.checkAssignmentUniqueness(
      _assignedBusinessTerm.bieId, _assignedBusinessTerm.bieType,
      _assignedBusinessTerm.businessTermId, _assignedBusinessTerm.typeCode,
      _assignedBusinessTerm.primaryIndicator, _assignedBusinessTerm.assignedBizTermId)
      .subscribe(resp => {
      if (!resp) {
        this.openDialogAssignedBusinessTermUpdate();
        return;
      }
      return callbackFn && callbackFn(_assignedBusinessTerm);
    });
  }

  checkIfPrimaryWillBeOverwrittenAndDoUpdate(_assignedBusinessTerm: AssignedBusinessTermDetails) {
    if (_assignedBusinessTerm.primaryIndicator) {
      return this.service.findIfPrimaryExist(_assignedBusinessTerm.bieId,
        _assignedBusinessTerm.bieType, _assignedBusinessTerm.primaryIndicator)
        .subscribe(resp => {
        if (resp && resp.list && resp.list.some(entry => entry.assignedBizTermId !== _assignedBusinessTerm.assignedBizTermId)) {
          const dialogConfig = this.confirmDialogService.newConfig();
          dialogConfig.data.header = 'Overwrite previous preferred business term?';
          dialogConfig.data.content = [
            'The preferred business term already exists for the selected BIE.',
            'Are you sure you want to do the update and overwrite the previous preferred business term assignment?'
          ];
          dialogConfig.data.action = 'Update';
          this.confirmDialogService.open(dialogConfig).afterClosed()
            .subscribe(result => {
              if (result) {
                this.doUpdate(_assignedBusinessTerm);
              }
            });
        } else {
          this.doUpdate(_assignedBusinessTerm);
        }
      });
    }
    else {
      this.doUpdate(_assignedBusinessTerm);
    }
  }

  doUpdate(assignedBusinessTerm: AssignedBusinessTermDetails) {
    this.service.updateAssignment(assignedBusinessTerm).subscribe(_ => {
      this.hashCode = hashCode(assignedBusinessTerm);
      setAppTitleIfPresent(this.titleService, assignedBusinessTerm.businessTerm, 'Business Term Assignment');
      this.snackBar.open('Updated', '', {
        duration: 3000,
      });
      this.router.navigateByUrl('/business_term_management/assign_business_term');
    });
  }

  openDialogAssignedBusinessTermUpdate() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Invalid parameters';
    dialogConfig.data.content = [
      'Another business term assignment for the same BIE and type code already exists!'
    ];

    this.confirmDialogService.open(dialogConfig).afterClosed().subscribe(_ => {});
  }

  discard() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Discard business term assignment?';
    dialogConfig.data.content = [
      'Are you sure you want to discard this business term assignment?',
      'The business term assignment will be permanently removed.'
    ];
    dialogConfig.data.action = 'Discard';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          // #1752 - C1: discard the *assignment* (asbie_bizterm/bbie_bizterm), not the catalog
          // business term. The single-arg delete() targets the catalog DELETE keyed by
          // business_term_id; deleteAssignments() targets DELETE /assign/{type}/{id}.
          this.service.deleteAssignments([this.assignedBusinessTerm]).subscribe(_ => {
            this.snackBar.open('Discarded', '', {
              duration: 3000,
            });
            this.router.navigateByUrl('/business_term_management/assign_business_term');
          });
        }
      });
  }

  isDirty(): boolean {
    return !!this.assignedBusinessTerm.assignedBizTermId
      || this.assignedBusinessTerm.typeCode && this.assignedBusinessTerm.typeCode.length > 0
      || this.assignedBusinessTerm.primaryIndicator != null;
  }

  followTheExternalUri() {
    openExternalUrl(this.assignedBusinessTerm.externalReferenceUri);
  }

}
