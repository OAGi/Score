import {ChangeDetectionStrategy, Component, input} from '@angular/core';

/** The term that was searched, and the term that the list is of in its place. */
export interface QueryCorrection {
  requested: string;
  shown: string;
}

/** Says above a list that it is of another search term than the requested one. */
@Component({
  selector: 'score-corrected-query',
  changeDetection: ChangeDetectionStrategy.OnPush,
  // The live region has to be there before its text, or the text is not announced.
  template: `
    <div role="status">
      @if (correction(); as correction) {
        <div class="corrected-query">
          No results for “{{ correction.requested }}”. Showing results for <b>“{{ correction.shown }}”</b>.
        </div>
      }
    </div>`,
  styles: `
    :host {
      display: block;
    }

    .corrected-query {
      margin-left: 1rem;
      font-size: 13px;
    }`
})
export class CorrectedQueryComponent {
  readonly correction = input<QueryCorrection | null>(null);
}
