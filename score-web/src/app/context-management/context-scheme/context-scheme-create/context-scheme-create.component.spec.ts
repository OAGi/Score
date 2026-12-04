import { ContextSchemeCreateComponent } from './context-scheme-create.component';
import { ContextSchemeValue } from '../domain/context-scheme';

describe('ContextSchemeCreateComponent', () => {
  it('should be defined', () => {
    expect(ContextSchemeCreateComponent).toBeTruthy();
  });
});

function value(guid: string | undefined, val: string, meaning = ''): ContextSchemeValue {
  return { guid, value: val, meaning } as ContextSchemeValue;
}

/**
 * Issue #1744 class regression: the create page's context-scheme-value de-duplication must exclude the
 * row being edited (by guid). Before the fix, editing an existing value in place (e.g. changing only its
 * Meaning) matched the value against itself and was wrongly rejected as a duplicate. The check is pure,
 * so it is bound to a minimal `this` with just the MatTableDataSource (no Angular wiring required).
 */
describe('ContextSchemeCreateComponent.isDuplicateContextSchemeValue (#1744 class)', () => {
  function ctxWith(data: ContextSchemeValue[]): any {
    const ctx: any = { values: data };
    ctx.isDuplicateContextSchemeValue = ContextSchemeCreateComponent.prototype.isDuplicateContextSchemeValue;
    return ctx;
  }

  it('does NOT flag an existing value edited in place (same guid, meaning changed)', () => {
    const ctx = ctxWith([value('g1', 'US', 'United States')]);
    expect(ctx.isDuplicateContextSchemeValue(value('g1', 'US', 'USA'))).toBe(false);
  });

  it('flags editing one row to a value already held by a DIFFERENT row', () => {
    const ctx = ctxWith([value('g1', 'US', 'United States'), value('g2', 'CA', 'Canada')]);
    expect(ctx.isDuplicateContextSchemeValue(value('g2', 'US', 'Canada'))).toBe(true);
  });

  it('flags a newly added value (no guid yet) that duplicates an existing row', () => {
    const ctx = ctxWith([value('g1', 'US', 'United States')]);
    expect(ctx.isDuplicateContextSchemeValue(value(undefined, 'US'))).toBe(true);
  });

  it('allows a distinct newly added value', () => {
    const ctx = ctxWith([value('g1', 'US', 'United States')]);
    expect(ctx.isDuplicateContextSchemeValue(value(undefined, 'CA'))).toBe(false);
  });
});

/**
 * Whitespace-only Scheme ID, Agency ID and Version must keep the Create button disabled.
 */
describe('ContextSchemeCreateComponent.isDisabled', () => {
  function disabledFor(overrides: any): boolean {
    const ctx: any = {
      disabled: false,
      contextSchemeCreateRequest: {
        contextCategoryId: 1, schemeName: 'Name', schemeId: 'GEO', schemeAgencyId: 'OAGi', schemeVersionId: '1.0',
        ...overrides
      }
    };
    return ContextSchemeCreateComponent.prototype.isDisabled.call(ctx);
  }

  it('is enabled when every required field has text', () => {
    expect(disabledFor({})).toBe(false);
  });

  it('is disabled when Scheme ID, Agency ID or Version is whitespace-only', () => {
    expect(disabledFor({ schemeId: '   ' })).toBe(true);
    expect(disabledFor({ schemeAgencyId: '   ' })).toBe(true);
    expect(disabledFor({ schemeVersionId: '   ' })).toBe(true);
  });
});
