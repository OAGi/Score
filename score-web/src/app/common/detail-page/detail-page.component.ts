import { AfterViewInit, ChangeDetectionStrategy, Component, ElementRef, Input, OnDestroy, signal, ViewChild } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { BasePageComponent } from '../base-page/base-page.component';

/**
 * Common shell of a detail (or create) screen, derived from `BasePageComponent` (title, toolbar) with content sections and the bottom action buttons.
 *
 * Content projection slots:
 *  - `[detailTitle]`    optional replacement of the plain title (e.g. a title with a library selector)
 *  - `[detailToolbar]`  optional elements shown at the right of the title
 *  - default            the content, normally one or more `<score-detail-card>`
 *  - `[detailActions]`  buttons of the bottom action group (rendered when `showActions` is true)
 *  - `[detailAfterActions]` content rendered below the action group
 *
 * `actionsShown`: for a screen whose main action becomes available once required input is provided. When the bottom of the
 * page is already visible, the action bar stays in place; when scrolled above the bottom and `actionsShown` is true, it
 * sticks to the bottom of the viewport with a shadow, and lands back in place once scrolled to the end. Leave it `null`
 * (default) for the plain bar.
 */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  host: {
    '[class.actions-conditional]': 'actionsShown !== null',
    '[class.actions-shown]': 'actionsShown === true',
    '[class.actions-floating]': 'floating()',
    '[class.actions-entering]': 'actionsEntering'
  },
  imports: [NgTemplateOutlet, BasePageComponent],
  selector: 'score-detail-page',
  styleUrl: './detail-page.component.css',
  templateUrl: './detail-page.component.html'
})
export class DetailPageComponent implements AfterViewInit, OnDestroy {
  /** Plain title; leave it `null` when the title is given through `[detailTitle]`. */
  @Input() title: string | null = null;
  @Input() subtitle = '';
  @Input() toolbarClass = 'bg-white';
  /** Pushes `[detailToolbar]` to the right of the title. */
  @Input() spacer = true;
  @Input() loading = false;
  @Input() showActions = true;
  /** Bootstrap column class of the action group. */
  @Input() actionsColumn = 'col-12';
  /** Wraps the action buttons in a `.actions` div; some screens place them directly in the column. */
  @Input() actionsWrapper = true;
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
