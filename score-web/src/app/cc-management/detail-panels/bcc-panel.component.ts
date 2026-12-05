import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { MatTooltipModule } from '@angular/material/tooltip';
import { TranslatePipe } from '@ngx-translate/core';
import { trim } from '../../common/utility';

import { BccNodeInfo, EntityType, EntityTypes } from '../domain/core-component-node';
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

import { UnboundedPipe } from '../../common/utility';

/**
 * The detail of a BCC node (core component screens).
 * The cardinality controls belong to the screen (it validates them and keeps the tree in step); without them the cardinality is shown read-only.
 */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [A11yModule, BidiModule, ObserversModule, OverlayModule, PlatformModule, PortalModule, ScrollingModule, CdkStepperModule, CdkTableModule, MatAutocompleteModule, MatBadgeModule, MatButtonModule, MatButtonToggleModule, MatCardModule, MatCheckboxModule, MatChipsModule, MatDatepickerModule, MatDialogModule, MatExpansionModule, MatFormFieldModule, MatGridListModule, MatIconModule, MatInputModule, MatListModule, MatMenuModule, MatProgressBarModule, MatProgressSpinnerModule, MatRadioModule, MatRippleModule, MatSelectModule, MatSidenavModule, MatSlideToggleModule, MatSliderModule, MatSortModule, MatSnackBarModule, MatStepperModule, MatTableModule, MatMultiSortModule, MatTreeModule, MatPaginatorModule, MatTabsModule, MatToolbarModule, MatNativeDateModule, MatIconButtonSizesModule, NgxMatSelectSearchModule, FormsModule, ReactiveFormsModule, MatTooltipModule, TranslatePipe, UnboundedPipe],
  selector: 'score-cc-bcc-panel',
  styleUrl: './cc-panel.css',
  templateUrl: './bcc-panel.component.html'
})
export class BccPanelComponent {

  protected readonly trim = trim;
  protected readonly entityTypes: EntityType[] = EntityTypes;

  @Input({ required: true }) detail: BccNodeInfo;
  /** State and access of the root node of the screen. */
  @Input() state = '';
  @Input() access = '';
  /** Whether the fields can be edited. */
  @Input() editable = false;
  @Input() deprecatable = false;
  /** The entity type cannot be changed (revision association, or the data type has supplementary components). */
  @Input() entityTypeLocked = false;
  @Input() canCopyDefinition = true;
  @Input() cardinalityMin: FormControl | undefined;
  @Input() cardinalityMax: FormControl | undefined;

  /** The definition to copy onto the root node's definition. */
  @Output() definitionCopy = new EventEmitter<string>();
  @Output() entityTypeChange = new EventEmitter<void>();

  copyToDefinition(text: string) {
    this.definitionCopy.emit(text);
  }
}
