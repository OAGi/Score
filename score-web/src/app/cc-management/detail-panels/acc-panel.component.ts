import { AsyncPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, EventEmitter, inject, Input, Output } from '@angular/core';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { MatTooltipModule } from '@angular/material/tooltip';
import { TranslatePipe } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import { trim } from '../../common/utility';

import { NamespaceSummary } from '../../namespace-management/domain/namespace';
import { CcAccNodeInfo, OagisComponentType, OagisComponentTypes } from '../domain/core-component-node';
import { GithubIntegrationService } from '../domain/github-integration.service';
import { GithubIssueBoxComponent } from '../github-issue-box/github-issue-box.component';
import { selectableNamespaces } from './selectable-namespaces';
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

/** Which fields of the ACC panel the screen lets the user change. Every field is read-only unless the screen says so. */
export interface AccPanelEditable {
  objectClassTerm?: boolean;
  componentType?: boolean;
  abstract?: boolean;
  deprecated?: boolean;
  /** Pick the namespace from the searchable list (`namespaceFilter`, `filteredNamespaces`). */
  namespace?: boolean;
  /** Definition Source and Definition. */
  definition?: boolean;
}

/**
 * The detail of an ACC node (core component screens).
 *
 * The screen decides what is editable (`editable`) and brings the generate / undo buttons, which depend on its AI
 * state: put them into `[nameActions]` and `[definitionActions]`.
 */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [A11yModule, BidiModule, ObserversModule, OverlayModule, PlatformModule, PortalModule, ScrollingModule, CdkStepperModule, CdkTableModule, MatAutocompleteModule, MatBadgeModule, MatButtonModule, MatButtonToggleModule, MatCardModule, MatCheckboxModule, MatChipsModule, MatDatepickerModule, MatDialogModule, MatExpansionModule, MatFormFieldModule, MatGridListModule, MatIconModule, MatInputModule, MatListModule, MatMenuModule, MatProgressBarModule, MatProgressSpinnerModule, MatRadioModule, MatRippleModule, MatSelectModule, MatSidenavModule, MatSlideToggleModule, MatSliderModule, MatSortModule, MatSnackBarModule, MatStepperModule, MatTableModule, MatMultiSortModule, MatTreeModule, MatPaginatorModule, MatTabsModule, MatToolbarModule, MatNativeDateModule, MatIconButtonSizesModule, NgxMatSelectSearchModule, AsyncPipe, FormsModule, ReactiveFormsModule, MatTooltipModule, TranslatePipe, GithubIssueBoxComponent],
  selector: 'score-cc-acc-panel',
  styleUrl: './cc-panel.css',
  templateUrl: './acc-panel.component.html'
})
export class AccPanelComponent {

  protected githubService = inject(GithubIntegrationService);
  protected readonly trim = trim;
  protected readonly componentTypes: OagisComponentType[] = OagisComponentTypes;

  @Input({ required: true }) detail: CcAccNodeInfo;
  /** State and access of the root node of the screen. */
  @Input() state = '';
  @Input() access = '';
  @Input() currentUser = '';
  @Input() editable: AccPanelEditable = {};
  /** The Component Type options the screen allows to pick, and to show at all. */
  @Input() isValidAttributeGroup: (componentType: string) => boolean = () => true;
  @Input() componentTypeAble: (componentType: string) => boolean = () => true;
  @Input() namespaces: NamespaceSummary[] = [];
  @Input() isDeveloper = false;
  @Input() namespaceFilter: FormControl | undefined;
  @Input() filteredNamespaces: Observable<NamespaceSummary[]> | undefined;
  /** Whether the GitHub issues of this component can be edited. */
  @Input() githubEditable = false;
  @Input() canCopyDefinition = true;

  /** The definition to copy onto the root node's definition. */
  @Output() definitionCopy = new EventEmitter<string>();

  getSelectableNamespaces(namespaceId?: number): NamespaceSummary[] {
    return selectableNamespaces(this.namespaces, this.isDeveloper, namespaceId);
  }

  openInNewTab(url: string) {
    window.open(url, '_blank');
  }

  copyToDefinition(text: string) {
    this.definitionCopy.emit(text);
  }
}
