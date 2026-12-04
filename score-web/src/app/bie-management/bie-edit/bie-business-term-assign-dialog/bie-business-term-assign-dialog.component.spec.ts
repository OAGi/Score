import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { HttpParams } from '@angular/common/http';
import { BusinessTermWhereUsedDialogComponent } from '../../../business-term-management/business-term-where-used-dialog/business-term-where-used-dialog.component';
import { SelectionModel } from '@angular/cdk/collections';
import { BieBusinessTermAssignDialogComponent } from './bie-business-term-assign-dialog.component';

/**
 * In-place Business Term assign dialog. The rows are chosen in the `score-table-view` (multi-select, keyed by
 * businessTermId, every row can be chosen); the Create-enablement logic is a pure function of `this`, so bind the prototype
 * method to a minimal data bag — no Angular wiring required (mirrors the bie-oas-doc-add-dialog spec).
 */
function dialogCtx(): any {
  const ctx: any = {
    selection: new SelectionModel<number>(true, []),
    busy: () => false,
    view: () => ({ loading: () => false })
  };
  ctx.isCreateDisabled = BieBusinessTermAssignDialogComponent.prototype.isCreateDisabled;
  return ctx;
}

describe('BieBusinessTermAssignDialogComponent selection', () => {
  it('disables Create until a business term is chosen', () => {
    const ctx = dialogCtx();
    expect(ctx.isCreateDisabled()).toBe(true);
    ctx.selection.select(10);
    expect(ctx.isCreateDisabled()).toBe(false);
  });

  it('is multi-select: choosing another row preserves the previous choice', () => {
    const ctx = dialogCtx();
    ctx.selection.select(10);
    ctx.selection.select(20);
    expect(ctx.selection.selected).toEqual([10, 20]);
    expect(ctx.isCreateDisabled()).toBe(false);
  });

  it('toggling the only selected row off disables Create', () => {
    const ctx = dialogCtx();
    ctx.selection.select(10);
    ctx.selection.deselect(10);
    expect(ctx.isCreateDisabled()).toBe(true);
  });

  it('disables Create while the list or the assignment is loading, even with a selection', () => {
    const ctx = dialogCtx();
    ctx.selection.select(10);
    ctx.busy = () => true;
    expect(ctx.isCreateDisabled()).toBe(true);
    ctx.busy = () => false;
    ctx.view = () => ({ loading: () => true });
    expect(ctx.isCreateDisabled()).toBe(true);
  });
});

describe('BieBusinessTermAssignDialogComponent used on the component', () => {
  const html = readFileSync(join(process.cwd(), 'src/app/bie-management/bie-edit/bie-business-term-assign-dialog/bie-business-term-assign-dialog.component.html'), 'utf8');

  let applied: Record<string, unknown> = {};

  function ctx(bieType: string): any {
    const getBusinessTermListPage = vi.fn().mockReturnValue('page');
    const open = vi.fn();
    const c: any = { data: { bieId: 7, bieType }, businessTermService: { getBusinessTermListPage }, dialog: { open } };
    c.load = (params: HttpParams) => c.businessTermService.getBusinessTermListPage(
      params.set(c.data.bieType === 'ASBIE' ? 'usedOnAsbieId' : 'usedOnBbieId', '' + c.data.bieId));
    c.openWhereUsedDialog = BieBusinessTermAssignDialogComponent.prototype.openWhereUsedDialog;
    c.appliedIds = (BieBusinessTermAssignDialogComponent.prototype as any).appliedIds;
    c.view = () => ({ filterValue: (key: string) => applied[key] });
    return c;
  }

  it('asks the list for the count on the component of the BBIE or the ASBIE', () => {
    const bbie = ctx('BBIE');
    bbie.load(new HttpParams());
    expect(bbie.businessTermService.getBusinessTermListPage.mock.calls[0][0].get('usedOnBbieId')).toBe('7');

    const asbie = ctx('ASBIE');
    asbie.load(new HttpParams());
    expect(asbie.businessTermService.getBusinessTermListPage.mock.calls[0][0].get('usedOnAsbieId')).toBe('7');
  });

  it('opens the Where Used dialog of the term of the row', () => {
    const c = ctx('BBIE');
    c.openWhereUsedDialog({ businessTermId: 12, businessTerm: 'SSN' });
    expect(c.dialog.open.mock.calls[0][0]).toBe(BusinessTermWhereUsedDialogComponent);
    expect(c.dialog.open.mock.calls[0][1].data).toEqual(
      { businessTermId: 12, businessTerm: 'SSN', releaseIds: [], businessContextIds: [] });
  });

  it('opens it with the branches and business contexts chosen in the search', () => {
    applied = { releaseIdList: ['3', '5'], businessContextIdList: '8,9' };
    const c = ctx('BBIE');
    c.openWhereUsedDialog({ businessTermId: 12, businessTerm: 'SSN' });
    expect(c.dialog.open.mock.calls[0][1].data).toEqual(
      { businessTermId: 12, businessTerm: 'SSN', releaseIds: [3, 5], businessContextIds: [8, 9] });
    applied = {};
  });

  it('shows the relevance column and the row menu with Where Used, and no suggestion block', () => {
    expect(html).toContain('scoreColumnDef="relevance"');
    expect(html).toContain('more_vert');
    expect(html).toContain('(click)="openWhereUsedDialog(contextMenuItem)"');
    expect(html).toContain('Where Used');
    expect(html).not.toContain('bt-assign-suggestion');
  });
});
