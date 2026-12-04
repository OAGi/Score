import {ChangeDetectionStrategy, Component, Input} from '@angular/core';

/** A shimmering placeholder for tabular data while rows are loading. */
@Component({
  selector: 'score-table-skeleton',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './table-skeleton.component.html',
  styleUrl: './table-skeleton.component.css',
})
export class TableSkeletonComponent {
  @Input() rows = 4;
  @Input() columns = 5;

  get rowSlots(): number[] {
    return Array.from({length: this.rows}, (_, i) => i);
  }

  get numSlots(): number[] {
    return Array.from({length: Math.max(this.columns - 1, 0)}, (_, i) => i);
  }
}
