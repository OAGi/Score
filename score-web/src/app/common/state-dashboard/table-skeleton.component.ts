import {ChangeDetectionStrategy, Component, Input} from '@angular/core';

/** A shimmering placeholder for tabular data while rows are loading. */
@Component({
  selector: 'score-table-skeleton',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <div class="table-skeleton" aria-busy="true" aria-label="Loading table">
      @for (row of rowSlots; track row) {
        <div class="table-skeleton-row" [style.grid-template-columns]="'2fr repeat(' + (columns - 1) + ', 1fr)'" aria-hidden="true">
          <span class="sk-block sk-col-user"></span>
          @for (col of numSlots; track col) {
            <span class="sk-block sk-col-num"></span>
          }
        </div>
      }
    </div>
  `,
  styles: [`
    :host { display: block; }

    .table-skeleton {
      display: flex;
      flex-direction: column;
      gap: 12px;
      padding: 12px 16px 14px;
    }

    .table-skeleton-row {
      display: grid;
      gap: 16px;
      align-items: center;
      padding: 6px 0;
    }

    .sk-block {
      display: block;
      border-radius: 6px;
      background: linear-gradient(90deg, #eef0f2 25%, #e2e5e9 50%, #eef0f2 75%);
      background-size: 200% 100%;
      animation: table-shimmer 1.4s ease-in-out infinite;
    }

    .sk-col-user { width: 65%; height: 16px; }
    .sk-col-num { width: 36px; height: 16px; }

    @keyframes table-shimmer {
      0% { background-position: 200% 0; }
      100% { background-position: -200% 0; }
    }
  `]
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
