import {ChangeDetectionStrategy, Component, inject, Input} from '@angular/core';
import {DatePipe, NgStyle} from '@angular/common';
import {RouterLink} from '@angular/router';
import {MatCardModule} from '@angular/material/card';
import {WebPageInfoService} from '../../basis/basis.service';

import {DateAgoPipe} from '../utility';

import {SeparatePipe} from '../utility';

/** A label and its value; `placeholder` is what is shown, dimmed, when there is no value (a pair without either is left out). */
type Pair = {label: string, value: string | number | undefined, placeholder?: string};

/** What the card shows of an item the user is working on. */
export interface WorkItemCard {
  /** The kind of item (ACC, BCCP, ...), as a label on the border at the top left; none for an item that has no kind to tell. */
  type?: string;
  title: string;
  link: string;
  state: string;
  /** The class of the state badge, which the global stylesheet colours: `cc-state` or `bie-state`. */
  stateClass: 'cc-state' | 'bie-state';
  /** At the right end of the line of the badges, in the header (e.g. the revision). */
  meta: Pair[];
  /** What the item is, briefly, in the middle (e.g. the module and the definition). A pair without a value is left out. */
  details: Pair[];
  /** When the item was last updated, shown as how long ago (the exact time is its tooltip). */
  updatedWhen?: Date;
}

/**
 * An item the user is working on, as a card with the border and the type of the cards of the home page: its name with its type and its
 * state badge (as the lists show it) at the left, its revision and update at the right end, and a few of its details below.
 */
@Component({
  selector: 'score-work-item-card',
  standalone: true,
  imports: [RouterLink, DatePipe, NgStyle, MatCardModule, DateAgoPipe, SeparatePipe],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './work-item-card.component.html',
  styleUrl: './work-item-card.component.css'
})
export class WorkItemCardComponent {
  private webPageInfo = inject(WebPageInfoService);

  @Input() item: WorkItemCard | undefined;
  @Input() loading?: boolean;

  get isLoading(): boolean {
    return this.loading ?? !this.item;
  }

  /** The colours of the state as the configuration has them now: read when it is drawn, as the configuration may arrive or change later. */
  get stateStyle(): Record<string, string> {
    if (!this.item) {
      return {};
    }
    const colors = this.webPageInfo.getComponentStateColorSet(this.item.state);
    return colors ? {'background-color': colors.background, 'color': colors.font} : {};
  }

  hasValue(pair: Pair): boolean {
    return pair.value !== undefined && pair.value !== null && pair.value !== '';
  }

  shown(pairs: Pair[]): Pair[] {
    return (pairs ?? []).filter(pair => this.hasValue(pair) || !!pair.placeholder);
  }
}
