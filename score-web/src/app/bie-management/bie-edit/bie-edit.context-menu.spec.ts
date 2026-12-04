import { vi } from 'vitest';
import { of, Subject, throwError } from 'rxjs';
import { BieEditComponent } from './bie-edit.component';

/**
 * What the context menu of an inherited reuse offers depends on the base BIE: it can override the reuse of the base only while the
 * base has one. The methods are invoked against a hand-built `this` (no Angular TestBed).
 */
describe('BieEditComponent context menu of an inherited reuse', () => {
  const proto: any = BieEditComponent.prototype;
  const BASE_ID = 10;

  const node = (extra: any = {}): any => ({
    bieType: 'ASBIEP', locked: false, reused: true, inherited: true,
    asccNode: { manifestId: 7 }, asbiePath: 'path', parent: { basedTopLevelAsbiepId: BASE_ID }, ...extra
  });

  function component(baseAsbie: any, baseAsbiep?: any): any {
    const c: any = Object.create(proto);
    c.service = {
      getAsbieDetailsByPath: vi.fn(() => baseAsbie),
      getAsbiepDetails: vi.fn(() => baseAsbiep ?? of({ ownerTopLevelAsbiep: { topLevelAsbiepId: 99 } }))
    };
    return c;
  }

  it('knows that the base has no reuse when the base has no association', () => {
    const c = component(of({ toAsbiepId: null }));
    c.onContextMenuOpen(node());
    expect(c.contextMenuBaseReuses).toBe(false);
    expect(c.service.getAsbiepDetails).not.toHaveBeenCalled();
  });

  it('knows that the base reuses a BIE when the target ASBIEP belongs to another BIE', () => {
    const c = component(of({ toAsbiepId: 5 }));
    c.onContextMenuOpen(node());
    expect(c.contextMenuBaseReuses).toBe(true);
  });

  it('knows that the base has no reuse when the target ASBIEP is its own', () => {
    const c = component(of({ toAsbiepId: 5 }), of({ ownerTopLevelAsbiep: { topLevelAsbiepId: BASE_ID } }));
    c.onContextMenuOpen(node());
    expect(c.contextMenuBaseReuses).toBe(false);
  });

  it('does not know when the base cannot be read, so that the menu is as it was', () => {
    const c = component(throwError(() => new Error('failed')));
    c.onContextMenuOpen(node());
    expect(c.contextMenuBaseReuses).toBeUndefined();
  });

  it('does not ask for a node that is not an inherited reuse', () => {
    const c = component(of({ toAsbiepId: 5 }));
    c.onContextMenuOpen(node({ inherited: false }));
    c.onContextMenuOpen(node({ reused: false }));
    expect(c.service.getAsbieDetailsByPath).not.toHaveBeenCalled();
    expect(c.contextMenuBaseReuses).toBeUndefined();
  });

  it('ignores the answer for a menu that is not open anymore', () => {
    const answer = new Subject<any>();
    const c = component(answer);
    const first = node();
    c.onContextMenuOpen(first);
    c.onContextMenuOpen(node({ inherited: false }));
    answer.next({ toAsbiepId: null });
    expect(c.contextMenuBaseReuses).toBeUndefined();
  });
});
