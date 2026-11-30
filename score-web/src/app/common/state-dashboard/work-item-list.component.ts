import {ChangeDetectionStrategy, Component, Input} from '@angular/core';
import {CarouselComponent} from '../carousel/carousel.component';
import {WorkItemCard, WorkItemCardComponent} from './work-item-card.component';

/** A carousel of recent work cards that shows skeleton cards on init until `items` arrives. */
@Component({
  selector: 'score-work-item-list',
  standalone: true,
  imports: [CarouselComponent, WorkItemCardComponent],
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    @if (isLoading) {
      <div class="work-skeleton-grid" aria-busy="true" aria-label="Loading recent work">
        @for (slot of skeletonSlots; track slot) {
          <score-work-item-card/>
        }
      </div>
    } @else if (items && items.length) {
      <score-carousel [perView]="perView" [perViewMedium]="perViewMedium" [perViewNarrow]="perViewNarrow">
        @for (card of items; track card.link) {
          <score-work-item-card [item]="card"/>
        }
      </score-carousel>
    } @else {
      <div class="work-empty">{{ emptyText }}</div>
    }
  `,
  styles: [`
    :host { display: block; }

    .work-skeleton-grid {
      display: grid;
      grid-template-columns: repeat(4, minmax(0, 1fr));
      gap: 16px;
      padding: 14px 0 8px;
    }

    @media (max-width: 1199px) {
      .work-skeleton-grid {
        grid-template-columns: repeat(3, minmax(0, 1fr));
      }
    }

    @media (max-width: 767px) {
      .work-skeleton-grid {
        grid-template-columns: repeat(2, minmax(0, 1fr));
      }
    }

    .work-empty {
      padding: 16px 0;
      color: rgba(0, 0, 0, .54);
    }
  `]
})
export class WorkItemListComponent {
  @Input() items: WorkItemCard[] | undefined;
  @Input() emptyText = 'No recent work';
  @Input() loading?: boolean;
  @Input() perView = 4;
  @Input() perViewMedium = 3;
  @Input() perViewNarrow = 2;

  readonly skeletonSlots = [0, 1, 2, 3];

  get isLoading(): boolean {
    return this.loading ?? (this.items === undefined);
  }
}
