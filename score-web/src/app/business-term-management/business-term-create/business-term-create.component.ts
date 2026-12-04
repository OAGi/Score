import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { Location } from '@angular/common';
import { ActivatedRoute, Router } from '@angular/router';
import { BusinessTermService } from '../domain/business-term.service';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ConfirmDialogService } from '../../common/confirm-dialog/confirm-dialog.service';
import { BusinessTermDetails } from '../domain/business-term';
import { DetailPageComponent } from '../../common/detail-page/detail-page.component';
import { DetailCardComponent } from '../../common/detail-card/detail-card.component';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { FormsModule } from '@angular/forms';
import { MatButton } from '@angular/material/button';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, DetailCardComponent, MatFormField, MatLabel, MatInput, FormsModule, MatButton],
  selector: 'score-business-term-create',
  styleUrl: './business-term-create.component.css',
  templateUrl: './business-term-create.component.html'
})
export class BusinessTermCreateComponent implements OnInit {
  private service = inject(BusinessTermService);
  private location = inject(Location);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private snackBar = inject(MatSnackBar);
  private dialog = inject(MatDialog);
  private confirmDialogService = inject(ConfirmDialogService);

  title = 'Create Business Term';
  businessTerm: BusinessTermDetails;
  disabled: boolean;

  ngOnInit() {
    this.disabled = false;
    this.businessTerm = new BusinessTermDetails();
  }

  isDisabled(businessTerm: BusinessTermDetails) {
    return (this.disabled) ||
      (businessTerm.businessTerm === undefined || businessTerm.businessTerm === '') ||
      (businessTerm.externalReferenceUri === undefined || businessTerm.externalReferenceUri === '');
  }

  back() {
    this.location.back();
  }

  openDialogbusinessTermCreate() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Invalid parameters';
    dialogConfig.data.content = [
      'Another business term with the same business term and external reference URI already exists!'
    ];

    this.confirmDialogService.open(dialogConfig).afterClosed().subscribe(_ => {});
  }

  doCreate() {
    this.service.create(this.businessTerm).subscribe(_ => {
      this.snackBar.open('Created', '', {
        duration: 3000,
      });
      this.router.navigateByUrl('/business_term_management/business_term');
    });
  }

  create() {
    // Uniqueness is the (name + external reference URI) pair only; a same-name term with a
    // different URI is a distinct term, so it is not treated as a duplicate.
    this.checkUniqueness(this.businessTerm, (_) => {
      this.doCreate();
    });
  }

  checkUniqueness(businessTerm: BusinessTermDetails, callbackFn?) {
    this.service.checkUniqueness(
      businessTerm.businessTermId,
      businessTerm.businessTerm,
      businessTerm.externalReferenceUri).subscribe(resp => {
      if (!resp) {
        this.openDialogbusinessTermCreate();
        return;
      }
      return callbackFn && callbackFn();
    });
  }

  isDirty(): boolean {
    return !!this.businessTerm.businessTermId
      || this.businessTerm.businessTerm && this.businessTerm.businessTerm.length > 0
      || this.businessTerm.comment && this.businessTerm.comment.length > 0;
  }
}
