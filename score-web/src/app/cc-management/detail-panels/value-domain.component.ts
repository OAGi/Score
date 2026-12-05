import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatTableDataSource } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { AgencyIdListSummary } from '../../agency-id-list-management/domain/agency-id-list';
import { CodeListSummary } from '../../code-list-management/domain/code-list';

import { CcDtNodeInfo, CcDtScNodeInfo } from '../domain/core-component-node';
import { A11yModule } from '@angular/cdk/a11y';
import { BidiModule } from '@angular/cdk/bidi';
import { ObserversModule } from '@angular/cdk/observers';
import { OverlayModule } from '@angular/cdk/overlay';
import { PlatformModule } from '@angular/cdk/platform';
import { PortalModule } from '@angular/cdk/portal';
import { ScrollingModule } from '@angular/cdk/scrolling';
import { CdkStepperModule } from '@angular/cdk/stepper';
import { CdkTableModule } from '@angular/cdk/table';
import { MatAutocompleteModule } from '@angular/material/autocomplete';
import { MatBadgeModule } from '@angular/material/badge';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatCardModule } from '@angular/material/card';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatChipsModule } from '@angular/material/chips';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MatDialogModule } from '@angular/material/dialog';
import { MatExpansionModule } from '@angular/material/expansion';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatGridListModule } from '@angular/material/grid-list';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatListModule } from '@angular/material/list';
import { MatMenuModule } from '@angular/material/menu';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatRadioModule } from '@angular/material/radio';
import { MatRippleModule } from '@angular/material/core';
import { MatSelectModule } from '@angular/material/select';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatSliderModule } from '@angular/material/slider';
import { MatSortModule } from '@angular/material/sort';
import { MatSnackBarModule } from '@angular/material/snack-bar';
import { MatStepperModule } from '@angular/material/stepper';
import { MatTableModule } from '@angular/material/table';
import { MatMultiSortModule } from 'ngx-mat-multi-sort';

import { MatTreeModule } from '@angular/material/tree';
import { MatPaginatorModule } from '@angular/material/paginator';
import { MatTabsModule } from '@angular/material/tabs';
import { MatToolbarModule } from '@angular/material/toolbar';
import { MatNativeDateModule } from '@angular/material/core';
import { MatIconButtonSizesModule } from 'mat-icon-button-sizes';
import { NgxMatSelectSearchModule } from 'ngx-mat-select-search';

/**
 * The value domains of a Data Type or a Data Type Supplementary Component (BDT screen).
 *
 * The screen owns the table data and the selection, and does what Add, Discard and a change of the value domains
 * mean; this shows them and says what the user did.
 */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [A11yModule, BidiModule, ObserversModule, OverlayModule, PlatformModule, PortalModule, ScrollingModule, CdkStepperModule, CdkTableModule, MatAutocompleteModule, MatBadgeModule, MatButtonModule, MatButtonToggleModule, MatCardModule, MatCheckboxModule, MatChipsModule, MatDatepickerModule, MatDialogModule, MatExpansionModule, MatFormFieldModule, MatGridListModule, MatIconModule, MatInputModule, MatListModule, MatMenuModule, MatProgressBarModule, MatProgressSpinnerModule, MatRadioModule, MatRippleModule, MatSelectModule, MatSidenavModule, MatSlideToggleModule, MatSliderModule, MatSortModule, MatSnackBarModule, MatStepperModule, MatTableModule, MatMultiSortModule, MatTreeModule, MatPaginatorModule, MatTabsModule, MatToolbarModule, MatNativeDateModule, MatIconButtonSizesModule, NgxMatSelectSearchModule, FormsModule, MatTooltipModule],
  selector: 'score-cc-value-domain',
  styleUrl: './value-domain.css',
  templateUrl: './value-domain.component.html'
})
export class ValueDomainComponent {

  protected readonly columns: string[] = ['select', 'type', 'name', 'xbt'];
  protected readonly primitiveList = ['Binary', 'Boolean', 'Decimal', 'Double', 'Float', 'Integer', 'NormalizedString', 'String', 'TimeDuration', 'TimePoint', 'Token'];

  @Input({ required: true }) detail: CcDtNodeInfo | CcDtScNodeInfo;
  /** Whether the value domains belong to a Data Type or to a Supplementary Component. */
  @Input({ required: true }) kind: 'dt' | 'dtSc';
  @Input({ required: true }) dataSource: MatTableDataSource<any>;
  @Input() editable = false;
  /** Whether the Data Type has the token primitive, which Add needs. */
  @Input() hasToken = false;
  @Input() selected: any;
  /** The code lists / agency ID lists the row can still pick: the ones that no other row has. */
  @Input() filteredCodeLists: (element: any) => CodeListSummary[] = () => [];
  @Input() filteredAgencyIdLists: (element: any) => AgencyIdListSummary[] = () => [];

  @Output() add = new EventEmitter<void>();
  @Output() discard = new EventEmitter<void>();
  @Output() toggled = new EventEmitter<any>();
  @Output() valueDomainChange = new EventEmitter<void>();

  protected get awdPri(): 'dtAwdPri' | 'dtScAwdPri' {
    return this.kind === 'dt' ? 'dtAwdPri' : 'dtScAwdPri';
  }

  protected get groups(): any[] {
    return this.kind === 'dt' ? (this.detail as CcDtNodeInfo).dtAwdPriListByGroup : (this.detail as CcDtScNodeInfo).dtScAwdPriListByGroup;
  }

  /**
   * A row holds one list only, so the list of the previous type is cleared. The new one stays empty until it is picked.
   */
  onTypeChange(element: any) {
    const value = element[this.awdPri];
    if (element.type === 'Code List') {
      value.agencyIdList = undefined;
      value.codeList = new CodeListSummary();
    } else {
      value.codeList = undefined;
      value.agencyIdList = new AgencyIdListSummary();
    }
    this.valueDomainChange.emit();
  }

  compareCodeList(a: CodeListSummary, b: CodeListSummary): boolean {
    return !!a && !!b && a.codeListManifestId === b.codeListManifestId;
  }

  compareAgencyIdList(a: AgencyIdListSummary, b: AgencyIdListSummary): boolean {
    return !!a && !!b && a.agencyIdListManifestId === b.agencyIdListManifestId;
  }
}
