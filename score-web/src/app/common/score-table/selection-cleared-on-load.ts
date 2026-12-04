import { SelectionModel } from '@angular/cdk/collections';
import { MonoTypeOperatorFunction } from 'rxjs';
import { tap } from 'rxjs/operators';

/**
 * For the `load` of a table of which one row is picked: nothing that is not shown stays picked. The rows of a page are
 * new objects, so the selection is cleared when a page arrives, and when a load fails and the list is emptied.
 * (A table of which several rows are picked keeps them across loads instead, by comparing them by their ID.)
 */
export function selectionClearedOnLoad<T>(selection: () => SelectionModel<unknown> | null): MonoTypeOperatorFunction<T> {
  const clear = () => selection()?.clear();
  return tap<T>({ next: clear, error: clear });
}
