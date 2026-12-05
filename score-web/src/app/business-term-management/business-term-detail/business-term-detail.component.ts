import { Component, OnInit, ViewChild, inject, ChangeDetectionStrategy } from '@angular/core';
import { Location } from '@angular/common';
import { ActivatedRoute, Router } from '@angular/router';
import { BusinessTermService } from '../domain/business-term.service';
import { BusinessTermDetails } from '../domain/business-term';
import { MatDialog } from '@angular/material/dialog';
import { MatPaginator } from '@angular/material/paginator';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatSort } from '@angular/material/sort';
import { hashCode, openExternalUrl } from '../../common/utility';
import { forkJoin } from 'rxjs';
import { ConfirmDialogService } from '../../common/confirm-dialog/confirm-dialog.service';
import { Title } from '@angular/platform-browser';
import { setAppTitleIfPresent } from '../../common/app-title.strategy';
import { DetailPageComponent } from '../../common/detail-page/detail-page.component';
import { DetailCardComponent } from '../../common/detail-card/detail-card.component';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { FormsModule } from '@angular/forms';
import { MatIconButton, MatButton } from '@angular/material/button';
import { MatIconButtonSizesModule } from 'mat-icon-button-sizes';
import { MatTooltip } from '@angular/material/tooltip';
import { MatIcon } from '@angular/material/icon';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, DetailCardComponent, MatFormField, MatLabel, MatInput, FormsModule, MatIconButton, MatIconButtonSizesModule, MatTooltip, MatIcon, MatButton],
  selector: 'score-business-term-detail',
  styleUrl: './business-term-detail.component.css',
  templateUrl: './business-term-detail.component.html'
})
export class BusinessTermDetailComponent implements OnInit {
  private service = inject(BusinessTermService);
  private location = inject(Location);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private snackBar = inject(MatSnackBar);
  private dialog = inject(MatDialog);
  private confirmDialogService = inject(ConfirmDialogService);
  private titleService = inject(Title);

  title = 'Edit Business Term';
  businessTerm: BusinessTermDetails;
  hashCode;
  disabled: boolean;

  @ViewChild(MatSort, { static: true }) sort: MatSort;
  @ViewChild(MatPaginator, { static: true }) paginator: MatPaginator;

  ngOnInit() {
    this.businessTerm = new BusinessTermDetails();
    const businessTermId = this.route.snapshot.params.id;

    forkJoin(
      this.service.getBusinessTermDetails(businessTermId)
    )
      .subscribe(([businessTerm]) => {
        if (!businessTerm) {
          this.redirectToBusinessTermList();
          return;
        }

        this.businessTerm = businessTerm;
        setAppTitleIfPresent(this.titleService, this.businessTerm.businessTerm, 'Business Term');
        this.hashCode = hashCode(this.businessTerm);
      }, err => {
        if (err.status === 404) {
          this.redirectToBusinessTermList();
          return;
        }

        const errorMessage = (err.status === 403) ?
          'You do not have access permission.' : 'Something\'s wrong.';
        this.snackBar.open(errorMessage, '', {
          duration: 3000,
        });
        this.router.navigateByUrl('/business_term_management/business_term');
      });

  }

  private redirectToBusinessTermList() {
    this.snackBar.open('The requested business term is unavailable.', '', {
      duration: 3000,
    });
    this.router.navigateByUrl('/business_term_management/business_term');
  }

  isChanged() {
    return this.hashCode !== hashCode(this.businessTerm);
  }

  isDisabled(businessTerm1: BusinessTermDetails) {
    return (this.disabled) ||
      (businessTerm1.businessTermId === undefined || !businessTerm1.businessTermId) ||
      (businessTerm1.businessTerm === undefined || businessTerm1.businessTerm === '') ||
      (businessTerm1.externalReferenceUri === undefined || businessTerm1.externalReferenceUri === '');
  }

  back() {
    this.location.back();
  }

  update() {
    // Uniqueness is the (name + external reference URI) pair only; a same-name term with a
    // different URI is a distinct term, so it is not treated as a duplicate.
    this.checkUniqueness(this.businessTerm, (_) => {
      this.doUpdate();
    });
  }

  checkUniqueness(businessTerm: BusinessTermDetails, callbackFn?) {
    this.service.checkUniqueness(
      businessTerm.businessTermId,
      businessTerm.businessTerm,
      businessTerm.externalReferenceUri).subscribe(resp => {
      if (!resp) {
        this.openDialogBusinessTermUpdate();
        return;
      }
      return callbackFn && callbackFn();
    });
  }

  doUpdate() {
    this.service.update(this.businessTerm).subscribe(_ => {
      this.hashCode = hashCode(this.businessTerm);
      setAppTitleIfPresent(this.titleService, this.businessTerm.businessTerm, 'Business Term');
      this.snackBar.open('Updated', '', {
        duration: 3000,
      });
      this.router.navigateByUrl('/business_term_management/business_term');
    });
  }

  openDialogBusinessTermUpdate() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Invalid parameters';
    dialogConfig.data.content = [
      'Another business term with the same business term and external reference URI already exists!'
    ];

    this.confirmDialogService.open(dialogConfig).afterClosed().subscribe(_ => {});
  }

  discard() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Discard business term?';
    dialogConfig.data.content = [
      'Are you sure you want to discard this business term?',
      'The business term will be permanently removed.'
    ];
    dialogConfig.data.action = 'Discard';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.service.delete(this.businessTerm.businessTermId).subscribe(_ => {
            this.snackBar.open('Discarded', '', {
              duration: 3000,
            });
            this.router.navigateByUrl('/business_term_management/business_term');
          }, err => {
            this.snackBar.open('Discard\'s forbidden! The business term is used.', '', {
              duration: 5000,
            });
          });
        }
      });
  }

  isDirty(): boolean {
    return !!this.businessTerm.businessTermId
      || this.businessTerm.businessTerm && this.businessTerm.businessTerm.length > 0
      || this.businessTerm.comment && this.businessTerm.comment.length > 0;
  }

  followTheExternalUri() {
    openExternalUrl(this.businessTerm.externalReferenceUri);
  }

}
