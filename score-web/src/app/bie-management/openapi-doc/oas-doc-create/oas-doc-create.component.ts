import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { OasDoc } from '../domain/openapi-doc';
import { Location } from '@angular/common';
import { ActivatedRoute, Router } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { OpenAPIService } from '../domain/openapi.service';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { httpUrlValidator, optionalEmailValidator } from '../oas-doc-url.validator';
import { BusinessContextService } from '../../../context-management/business-context/domain/business-context.service';
import { AccountListService } from '../../../account-management/domain/account-list.service';
import { AuthService } from '../../../authentication/auth.service';
import { ConfirmDialogService } from '../../../common/confirm-dialog/confirm-dialog.service';
import { DetailPageComponent } from '../../../common/detail-page/detail-page.component';
import { DetailCardComponent } from '../../../common/detail-card/detail-card.component';
import { MatFormField, MatLabel, MatError } from '@angular/material/form-field';
import { MatSelect } from '@angular/material/select';
import { MatOption } from '@angular/material/autocomplete';
import { MatInput } from '@angular/material/input';
import { MatButton } from '@angular/material/button';
import { TranslatePipe } from '@ngx-translate/core';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, DetailCardComponent, MatFormField, MatLabel, MatSelect, MatOption, MatInput, FormsModule, ReactiveFormsModule, MatError, MatButton, TranslatePipe],
  selector: 'score-oas-doc-create',
  styleUrl: './oas-doc-create.component.css',
  templateUrl: './oas-doc-create.component.html'
})
export class OasDocCreateComponent implements OnInit {
  private bizCtxService = inject(BusinessContextService);
  private openAPIService = inject(OpenAPIService);
  private accountService = inject(AccountListService);
  private auth = inject(AuthService);
  private location = inject(Location);
  private router = inject(Router);
  private route = inject(ActivatedRoute);
  private snackBar = inject(MatSnackBar);
  private confirmDialogService = inject(ConfirmDialogService);

  title = 'Create OpenAPI Document';
  subtitle = 'OpenAPI Document Metadata';
  oasDoc: OasDoc;
  disabled: boolean;
  contactUrl = new FormControl('', [httpUrlValidator]);
  contactEmail = new FormControl('', [optionalEmailValidator]);
  licenseUrl = new FormControl('', [httpUrlValidator]);
  termServiceUrl = new FormControl('', [httpUrlValidator]);

  ngOnInit(): void {
    this.disabled = false;
    this.oasDoc = new OasDoc();
    // Issue #1610 / #1760: default to the OpenAPI 3.1 family (matching the BIE Expression default),
    // where a request body on DELETE is honored. The backend pins the canonical patch (3.1.2) on generate.
    this.oasDoc.openAPIVersion = '3.1';
  }

  isDisabled(oasDoc: OasDoc) {
    return (this.disabled) ||
      (this.oasDoc.title === undefined || this.oasDoc.title.trim() === '') ||
      (this.oasDoc.openAPIVersion === undefined || this.oasDoc.openAPIVersion === '') ||
      (this.oasDoc.version === undefined || this.oasDoc.version === '') ||
      this.termServiceUrl.invalid || this.contactUrl.invalid ||
      this.contactEmail.invalid || this.licenseUrl.invalid;
  }

  back() {
    this.location.back();
  }

  openDialogOasDocCreate() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Invalid parameters';
    dialogConfig.data.content = ['Another OpenAPI Doc with the same title, OpenAPI Version and Doc Version already exists!'];
    this.confirmDialogService.open(dialogConfig).afterClosed().subscribe(_ => {
    });
  }

  doCreate() {
    this.openAPIService.createOasDoc(this.oasDoc).subscribe(_ => {
      this.snackBar.open('Created', '', {
        duration: 3000,
      });
      this.router.navigateByUrl('/profile_bie/express/oas_doc');
    });
  }

  create() {
    this.checkUniqueness(this.oasDoc, () => this.doCreate());
  }

  checkUniqueness(oasDoc: OasDoc, callbackFn?) {
    this.openAPIService.checkUniqueness(oasDoc).subscribe(resp => {
      if (!resp) {
        this.openDialogOasDocCreate();
        return;
      }
      return callbackFn && callbackFn();
    });
  }
}
