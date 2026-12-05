import { AfterViewInit, ChangeDetectionStrategy, Component, ElementRef, Input, OnDestroy, signal, ViewChild } from '@angular/core';
import { MatCardModule } from '@angular/material/card';
import { BasePageComponent } from '../base-page/base-page.component';

/**
 * Common shell of a list screen, derived from `BasePageComponent` (title + action buttons) around a `score-table-view`, which brings
 * its own filter, columns, table and paginator.
 *
 * Content projection slots:
 *  - `[listTitle]`     optional replacement of the plain title (e.g. a title with a library selector)
 *  - `[listActions]`   buttons shown at the right of the title
 *  - `[listHeader]`    optional content above the table view, inside the card (e.g. a notice)
 *  - (default)         the `score-table-view`
 *  - `[listExtra]`     anything rendered after the table view (e.g. context menus)
 *  - `[listFooter]`    content below the card, inside the section
 *  - `[listActionBar]` buttons of the action group below the card (e.g. Back / Next of a wizard step); the group is hidden when empty
 *
 * `actionsShown`: for a list screen whose main action needs a selection. When the bottom of the page is already visible,
 * the action bar stays in place; when scrolled above the bottom and `actionsShown` is true, it sticks to the bottom of the
 * viewport with a shadow, and lands back in place once scrolled to the end. Leave it `null` (default) for the plain bar.
 */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  host: {
    '[class.actions-conditional]': 'actionsShown !== null',
    '[class.actions-shown]': 'actionsShown === true',
    '[class.actions-floating]': 'floating()',
    '[class.actions-entering]': 'actionsEntering'
  },
  imports: [BasePageComponent, MatCardModule],
  selector: 'score-list-page',
  styleUrl: './list-page.component.css',
  templateUrl: './list-page.component.html'
})
export class ListPageComponent implements AfterViewInit, OnDestroy {
  /** Plain title; leave it `null` when the title is given through `[listTitle]`. */
  @Input() title: string | null = null;
  @Input() subtitle = '';
  /** Class(es) of the title toolbar; a sub-title is stacked under the title on top of them. */
  @Input() toolbarClass = 'bg-white';
  /** Pushes `[listActions]` to the right of the title. */
  @Input() spacer = true;
  /** Whether the action bar is shown on a screen narrower than a desktop (see above); `null`: always shown. */
  @Input()
  get actionsShown(): boolean | null {
    return this._actionsShown;
  }
  set actionsShown(value: boolean | null) {
    if (value === true && this._actionsShown !== true && this.floating()) {
      this.actionsEntering = true;
    } else if (value !== true) {
      this.actionsEntering = false;
    }
    this._actionsShown = value;
  }
  private _actionsShown: boolean | null = null;

  /** Plays the slide-up entrance only when `actionsShown` becomes true while the bottom of the page is off-screen. */
  actionsEntering = false;

  /** The bar floats over the content (its own place is below the visible area), so it casts a shadow; once the end of the content is reached, where the sentinel after the bar is, it does not. */
  readonly floating = signal(false);

  @ViewChild('sentinel', { static: true }) private sentinel!: ElementRef<HTMLElement>;
  private observer?: IntersectionObserver;

  ngAfterViewInit(): void {
    if (typeof IntersectionObserver === 'undefined') {
      return;
    }
    this.observer = new IntersectionObserver(([entry]) => this.floating.set(!entry.isIntersecting));
    this.observer.observe(this.sentinel.nativeElement);
  }

  ngOnDestroy(): void {
    this.observer?.disconnect();
  }
}
