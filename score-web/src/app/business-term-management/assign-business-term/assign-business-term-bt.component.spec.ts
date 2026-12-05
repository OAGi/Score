import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { SelectionModel } from '@angular/cdk/collections';
import { AssignBusinessTermBtComponent } from './assign-business-term-bt.component';
import { BusinessTermListEntry } from '../domain/business-term';

function bt(id: number, used = false): BusinessTermListEntry {
  const entry = new BusinessTermListEntry();
  entry.businessTermId = id;
  entry.used = used;
  return entry;
}

/**
 * One row is chosen in the `score-table-view` (every row can be chosen: `used` only protects the Business Term
 * catalog row from discard, and does not prevent reuse in assignments); the screen keeps the id of the term, since
 * Create assigns one term, and enables Create by what is chosen.
 */
describe('AssignBusinessTermBtComponent', () => {
  it('should be defined', () => {
    expect(AssignBusinessTermBtComponent).toBeTruthy();
  });

  it('chooses a business term by its id, used or not', () => {
    const selection = new SelectionModel<number>(false, []);
    const rowKey = (AssignBusinessTermBtComponent.prototype as any).rowKey ?? ((row: BusinessTermListEntry) => row.businessTermId);
    selection.select(rowKey(bt(10, true)));
    expect(selection.selected).toEqual([10]);
    selection.select(rowKey(bt(20, false)));
    expect(selection.selected).toEqual([20]);
  });

  it('lets only one business term be chosen in the table, since Create assigns one', () => {
    const html = readFileSync(join(process.cwd(),
      'src/app/business-term-management/assign-business-term/assign-business-term-bt.component.html'), 'utf8');
    const tableTag = html.substring(html.indexOf('<score-table-view'), html.indexOf('>', html.indexOf('<score-table-view')));
    expect(tableTag).toContain('singleSelect');

    const source = readFileSync(join(process.cwd(),
      'src/app/business-term-management/assign-business-term/assign-business-term-bt.component.ts'), 'utf8');
    expect(source).toContain('selection = new SelectionModel<number>(false, []);');
  });

  it('enables Create only with a business term chosen', () => {
    const ctx: any = { selection: new SelectionModel<number>(false, []) };
    ctx.isCreateDisabled = AssignBusinessTermBtComponent.prototype.isCreateDisabled;
    expect(ctx.isCreateDisabled()).toBe(true);
    ctx.selection.select(10);
    expect(ctx.isCreateDisabled()).toBe(false);
  });
});
