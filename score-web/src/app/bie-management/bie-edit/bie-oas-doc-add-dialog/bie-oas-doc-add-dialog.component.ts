import { Component, inject, OnDestroy, OnInit, ChangeDetectionStrategy } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { EMPTY, ReplaySubject, Subject } from 'rxjs';
import { switchMap, tap } from 'rxjs/operators';
import { OpenAPIService } from '../../openapi-doc/domain/openapi.service';
import { BieForOasDoc, OasDoc, OasDocListRequest } from '../../openapi-doc/domain/openapi-doc';
import { OasOperationCandidate, OasOperationProposal } from '../../openapi-doc/domain/oas-doc-change';
import { initFilter } from '../../../common/utility';
import { DialogPageComponent } from '../../../common/dialog-page/dialog-page.component';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatSelect } from '@angular/material/select';
import { MatOption } from '@angular/material/autocomplete';
import { MatSelectSearchComponent } from 'ngx-mat-select-search';
import { MatInput } from '@angular/material/input';
import { MatCheckbox } from '@angular/material/checkbox';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { AsyncPipe } from '@angular/common';

export interface BieOasDocAddDialogData {
  topLevelAsbiepId: number;
  propertyTerm: string;
}

/**
 * Issue #1519: from a BIE root, add the BIE to an OpenAPI Document (the inverse of the doc-centric
 * "Add BIE" dialog). It reuses the existing assign endpoint (POST /api/oas_doc/{id}/bie_list), so the
 * created resource + operation + request/response + message-body chain and the #1732 operation id are
 * produced exactly as on the OpenAPI Document screen. The dialog only builds and returns the payload; the
 * caller performs the request so it can refresh the panel and surface backend validation (e.g. #1492 400).
 */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DialogPageComponent, MatFormField, MatLabel, MatSelect, FormsModule, MatOption, MatSelectSearchComponent, ReactiveFormsModule, MatInput, MatCheckbox, MatButton, MatIcon, AsyncPipe],
  selector: 'score-bie-oas-doc-add-dialog',
  styleUrl: './bie-oas-doc-add-dialog.component.css',
  templateUrl: './bie-oas-doc-add-dialog.component.html'
})
export class BieOasDocAddDialogComponent implements OnInit, OnDestroy {
  private openAPIService = inject(OpenAPIService);
  dialogRef = inject(MatDialogRef<BieOasDocAddDialogComponent>);
  data: BieOasDocAddDialogData = inject(MAT_DIALOG_DATA);

  loading = false;
  oasDocs: OasDoc[] = [];
  oasDocFilterCtrl: FormControl = new FormControl();
  filteredOasDocs: ReplaySubject<OasDoc[]> = new ReplaySubject<OasDoc[]>(1);

  selectedOasDoc: OasDoc;
  verb = 'GET';
  messageBody = 'Response';
  arrayIndicator = false;
  /** Suppress Root is the default when a BIE is added to an OpenAPI Document (Issue #1492). */
  suppressRootIndicator = true;

  ngOnInit(): void {
    this.loading = true;
    const request = new OasDocListRequest();
    request.page.sortActives = ['title'];
    request.page.sortDirections = ['asc'];
    request.page.pageIndex = 0;
    request.page.pageSize = 10000;
    this.openAPIService.getOasDocList(request).subscribe(resp => {
      this.oasDocs = resp.list || [];
      initFilter(this.oasDocFilterCtrl, this.filteredOasDocs, this.oasDocs, (e) => e.title);
      this.loading = false;
    });
  }

  /** What the server makes of the operation that adding makes, and whether it can be added: shown, not made here. */
  proposal?: OasOperationProposal;
  private readonly proposalRequests = new Subject<void>();
  private proposalSubscription = this.proposalRequests.pipe(
    tap(() => this.proposal = undefined), // not known until the server answers
    switchMap(() => this.selectedOasDoc ? this.openAPIService.proposeOperation(this.selectedOasDoc.oasDocId, this.candidate()) : EMPTY)
  ).subscribe(proposal => this.proposal = proposal);

  /** What the user has said of the operation: the server makes the rest. */
  candidate(): OasOperationCandidate {
    return {
      topLevelAsbiepId: this.data.topLevelAsbiepId, propertyTerm: this.data.propertyTerm,
      verb: this.verb, messageBody: this.messageBody, arrayIndicator: this.arrayIndicator
    };
  }

  /** The document, the verb, the message body or the array indicator was chosen: ask the server again. */
  propose(): void {
    this.proposalRequests.next();
  }

  ngOnDestroy(): void {
    this.proposalSubscription.unsubscribe();
  }

  get operationId(): string {
    return this.proposal?.operationId ?? '';
  }

  get resourcePath(): string {
    return this.proposal?.resourceName ?? '';
  }

  /** What the server says is wrong with adding it: the endpoint has the body already, the Operation ID is used... */
  get problems(): string[] {
    return (this.proposal?.violations ?? []).map(violation => violation.message);
  }

  get isValid(): boolean {
    return !!this.selectedOasDoc && !!this.verb && !!this.messageBody && !!this.proposal && this.proposal.violations.length === 0;
  }

  add(): void {
    if (!this.isValid) {
      return;
    }
    const row = new BieForOasDoc();
    row.oasDocId = this.selectedOasDoc.oasDocId;
    row.oasDocTitle = this.selectedOasDoc.title;
    row.oasDocVersion = this.selectedOasDoc.version;
    row.openAPIVersion = this.selectedOasDoc.openAPIVersion;
    row.topLevelAsbiepId = this.data.topLevelAsbiepId;
    row.propertyTerm = this.data.propertyTerm;
    row.tagName = this.data.propertyTerm;
    row.verb = this.verb;
    row.messageBody = this.messageBody;
    row.arrayIndicator = this.arrayIndicator;
    row.suppressRootIndicator = this.suppressRootIndicator;
    row.resourceName = this.proposal.resourceName;
    row.operationId = this.proposal.operationId;
    this.dialogRef.close(row);
  }

  cancel(): void {
    this.dialogRef.close();
  }
}
