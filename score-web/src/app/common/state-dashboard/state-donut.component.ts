import {ChangeDetectionStrategy, Component, Input, inject} from '@angular/core';
import {Router} from '@angular/router';
import {Destination, DestinationsDirective} from '../destinations/destinations';
import {StateProgressBarItem, stateProgressBarQuery} from '../state-progress-bar/state-progress-bar';

/* As in Angular Material Blocks' donut charts: the ring is about 40% of the outer radius (58) thick. */
const STROKE = 23;
const RADIUS = 58 - STROKE / 2;
/* The gap between two segments. */
const GAP = 1.5;
const CIRCUMFERENCE = 2 * Math.PI * RADIUS;

export interface DonutSegment {
  name: string;
  item: StateProgressBarItem;
  dash: string;
  offset: number;
}

/** A ring split by state, with the total in the middle. */
@Component({
  selector: 'score-state-donut',
  standalone: true,
  imports: [DestinationsDirective],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './state-donut.component.html',
  styleUrl: './state-donut.component.css'
})
export class StateDonutComponent {
  private readonly router = inject(Router);

  readonly radius = RADIUS;

  /** What the donut is of, for those who cannot see it. */
  @Input() label = '';
  @Input() loading?: boolean;

  segments: DonutSegment[] = [];
  total = 0;
  private hasData = false;

  get isLoading(): boolean {
    return this.loading ?? !this.hasData;
  }

  @Input() set data(items: StateProgressBarItem[] | undefined) {
    this.hasData = items !== undefined;
    const present = (items ?? []).filter(e => e.value > 0);
    this.total = present.reduce((sum, e) => sum + e.value, 0);
    let covered = 0;
    this.segments = present.map(e => {
      const length = (e.value / this.total) * CIRCUMFERENCE;
      const gap = present.length > 1 ? GAP : 0;
      const drawn = Math.max(length - gap, 0);
      const segment = {
        name: `${e.name} (${e.value})`,
        item: e,
        dash: `${drawn} ${CIRCUMFERENCE - drawn}`,
        offset: -covered
      };
      covered += length;
      return segment;
    });
  }

  /** The pages that a segment opens, as the chip of the state does: the ones the item names, or the list of its `href`. */
  destinationsOf(item: StateProgressBarItem): Destination[] {
    if (item.disabled) {
      return [];
    }
    return item.destinations ?? [{label: item.name, route: item.href[0], queryParams: {q: stateProgressBarQuery(item)}}];
  }

  /** Enter on a segment of one page opens it; a segment of several asks in a menu, which `scoreDestinations` opens. */
  openOnly(item: StateProgressBarItem) {
    const destinations = this.destinationsOf(item);
    if (destinations.length === 1) {
      this.router.navigate([destinations[0].route], {queryParams: destinations[0].queryParams});
    }
  }
}
