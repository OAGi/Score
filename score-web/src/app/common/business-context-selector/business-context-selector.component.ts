import { ChangeDetectionStrategy, Component, computed, input, output, ViewEncapsulation } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelectModule } from '@angular/material/select';
import { NgxMatSelectSearchModule } from 'ngx-mat-select-search';
import { BusinessContextSummary } from '../../context-management/business-context/domain/business-context';

/**
 * The business context selector that a list puts above its records, as the branch and library selectors are: several
 * business contexts to choose from, each with a check box, and none chosen by default (the list is not narrowed).
 * `selected` is the array of the chosen ones, and `selectedChange` brings the same type back.
 */
@Component({
  changeDetection: ChangeDetectionStrategy.OnPush,
  encapsulation: ViewEncapsulation.None,
  imports: [FormsModule, ReactiveFormsModule, MatFormFieldModule, MatSelectModule, NgxMatSelectSearchModule],
  selector: 'score-business-context-selector',
  styleUrl: './business-context-selector.component.css',
  templateUrl: './business-context-selector.component.html'
})
export class BusinessContextSelectorComponent {

  readonly businessContexts = input<BusinessContextSummary[]>([]);
  readonly selected = input<BusinessContextSummary[]>([]);
  /** The width of the selector; by default it follows the longest name, as far as 10 to 18rem. */
  readonly width = input<string | undefined>();
  readonly fittingWidth = computed(() => {
    const longest = this.businessContexts().reduce((max, c) => Math.max(max, c.name.length), 0);
    return this.width() ?? Math.min(18, Math.max(10, 7 + longest * 0.43)) + 'rem';
  });

  readonly selectedChange = output<BusinessContextSummary[]>();

  readonly filterCtrl = new FormControl<string>('', { nonNullable: true });
  private readonly filterText = toSignal(this.filterCtrl.valueChanges, { initialValue: '' });
  readonly filtered = computed(() => {
    const text = (this.filterText() ?? '').toLowerCase();
    return text ? this.businessContexts().filter(e => e.name.toLowerCase().includes(text)) : this.businessContexts();
  });

  /** The state of the select-all check box: checked when every business context is chosen, dashed when only some are. */
  readonly allSelected = computed(() => this.businessContexts().length > 0 && this.chosenCount() === this.businessContexts().length);
  readonly someSelected = computed(() => this.chosenCount() > 0 && !this.allSelected());
  private readonly chosenCount = computed(() => {
    const ids = new Set(this.businessContexts().map(c => c.businessContextId));
    return this.selected().filter(c => ids.has(c.businessContextId)).length;
  });

  readonly compareContext = (a?: BusinessContextSummary, b?: BusinessContextSummary) => a?.businessContextId === b?.businessContextId;

  toggleAll(selectAll: boolean) {
    this.selectedChange.emit(selectAll ? [...this.businessContexts()] : []);
  }
}
