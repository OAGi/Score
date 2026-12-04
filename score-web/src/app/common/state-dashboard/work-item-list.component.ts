import {ChangeDetectionStrategy, Component, Input} from '@angular/core';
import {CarouselComponent} from '../carousel/carousel.component';
import {WorkItemCard, WorkItemCardComponent} from './work-item-card.component';

/** A carousel of recent work cards that shows skeleton cards on init until `items` arrives. */
@Component({
  selector: 'score-work-item-list',
  standalone: true,
  imports: [CarouselComponent, WorkItemCardComponent],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './work-item-list.component.html',
  styleUrl: './work-item-list.component.css',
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
