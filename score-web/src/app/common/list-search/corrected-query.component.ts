import {ChangeDetectionStrategy, Component, computed, input, output, signal} from '@angular/core';
import {RelatedQuery, RelatedQueryType} from '../../basis/basis';

/** The heading of the terms of a type, when the user asks to see them. */
const TYPES: ReadonlyArray<{ type: RelatedQueryType; heading: string }> = [
  {type: 'FULL_FORM', heading: 'Full form'},
  {type: 'ABBREVIATION', heading: 'Abbreviation'},
  {type: 'ALIAS', heading: 'Same meaning'},
  {type: 'RELATED', heading: 'Related components'}
];

/** The term that was searched, and the term that the list is of in its place. */
export interface QueryCorrection {
  requested: string;
  shown: string;
}

/**
 * Says above a list that it is of another search term than the requested one, and that other terms with the same
 * meaning were searched as well, such as the abbreviation of a phrase, which the user can see and turn off. The first term is
 * named, and the others when the user asks, however they are related to the term.
 */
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
      @if (alsoSearched().length > 0) {
        <div class="corrected-query also-searched">
          @if (allShown()) {
            Including results with related terms
            (<button type="button" class="link" aria-expanded="true" (click)="toggle()">hide</button>).
          } @else if (alsoSearched().length === 1) {
            Including results for <b>“{{ alsoSearched()[0].query }}”</b>.
          } @else {
            Including results for <b>“{{ alsoSearched()[0].query }}”</b> and
            <button type="button" class="link" aria-expanded="false" (click)="toggle()">{{ alsoSearched().length - 1 }} more</button>.
          }
          Search only for “<button type="button" class="link search-only" (click)="searchOnly.emit()">{{ searchedTerm() }}</button>”
          @if (allShown()) {
            <ul class="related-terms">
              @for (group of groups(); track group.type) {
                <li>{{ group.heading }}: <b>{{ group.terms }}</b></li>
              }
            </ul>
          }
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
    }

    .related-terms {
      margin: 0.25rem 0 0;
      padding-left: 1.25rem;
    }

    .link {
      padding: 0;
      border: 0;
      background: none;
      color: var(--mat-sys-primary, #1a73e8);
      font: inherit;
      cursor: pointer;
    }

    .link:hover {
      text-decoration: underline;
    }`
})
export class CorrectedQueryComponent {
  readonly correction = input<QueryCorrection | null>(null);
  /** The other terms that were searched for as well. */
  readonly alsoSearched = input<RelatedQuery[]>([]);
  /** The term that the list is of, which "Search only for" keeps. */
  readonly searchedTerm = input('');
  /** The user asks to search only for the term as it is written. */
  readonly searchOnly = output<void>();

  /** The terms that were searched for as well, when the user asked to see them: they are of one search. */
  private readonly shownOf = signal('');
  private readonly key = computed(() => this.alsoSearched().map(r => r.type + r.query).join('\n'));
  protected readonly allShown = computed(() => this.shownOf() === this.key());
  /** The terms by how they are related to the one that was searched, in the order of {@link TYPES}. */
  protected readonly groups = computed(() => TYPES
    .map(({type, heading}) => {
      const terms = this.alsoSearched().filter(r => r.type === type).map(r => `“${r.query}”`);
      return {type, heading, count: terms.length, terms: terms.join(', ')};
    })
    .filter(group => group.count > 0));
  protected toggle() {
    this.shownOf.set(this.allShown() ? '' : this.key());
  }
}
