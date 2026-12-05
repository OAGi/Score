import { vi } from 'vitest';
import { FormControl } from '@angular/forms';
import { of, Subject } from 'rxjs';
import { BieEditComponent } from './bie-edit.component';
import { BusinessContext } from '../../context-management/business-context/domain/business-context';
import { BieReportComponent } from '../bie-report/bie-report.component';

describe('BieEditComponent', () => {
  it('should be defined', () => {
    expect(BieEditComponent).toBeTruthy();
  });

  describe('Set Children Max Cardinality to 1', () => {
    function child(name: string, cardinalityMin: number, children: any[] = []): any {
      const bbie: any = { cardinalityMax: -1 };
      return {name, cardinalityMin, used: true, bieType: 'BBIEP', children, detail: { bbie },
        get cardinalityMax() {
          return bbie.cardinalityMax;
        }};
    }

    function apply(node: any) {
      const component = Object.create(BieEditComponent.prototype);
      const snackBar = { open: vi.fn() };
      const resetCardinalities = vi.fn();
      const loaded: string[] = [];
      const dataSource = {loadDetails: (loadedNode: any, callback: (n: any) => void) => {
        loaded.push(loadedNode.name);
        callback(loadedNode);
      }};
      Object.assign(component, { snackBar, resetCardinalities, dataSource, selectedNode: node });
      component.setMaxCardinality(node);
      return { snackBar, resetCardinalities, loaded };
    }

    it('loads the details of a child before it changes it, and leaves a child whose maximum is already 1', () => {
      const unopened = child('Note', 0);
      const already = child('Code', 0);
      already.detail.bbie.cardinalityMax = 1;

      const { loaded } = apply({ children: [unopened, already] });

      expect(loaded).toEqual(['Note']);
      expect(unopened.detail.bbie.cardinalityMax).toBe(1);
    });

    it('changes nothing before the details have arrived', () => {
      const unopened = child('Note', 0);
      const component = Object.create(BieEditComponent.prototype);
      Object.assign(component, { snackBar: { open: vi.fn() }, resetCardinalities: vi.fn(), dataSource: { loadDetails: vi.fn() } });

      component.setMaxCardinality({ children: [unopened] });

      expect(unopened.detail.bbie.cardinalityMax).toBe(-1);
    });

    it('keeps the maximum of a child whose minimum is greater than 1 and names it', () => {
      const nested = child('Line', 1);
      const required = child('Expense Report', 2, [nested]);
      const optional = child('Note', 0);

      const { snackBar } = apply({ children: [required, optional] });

      expect(required.detail.bbie.cardinalityMax).toBe(-1);
      expect(optional.detail.bbie.cardinalityMax).toBe(1);
      expect(nested.detail.bbie.cardinalityMax).toBe(1);
      expect(snackBar.open.mock.calls[0][0]).toContain('Expense Report');
    });

    it('refreshes the cardinality fields after the changes and reports nothing when no child is skipped', () => {
      const only = child('Note', 1);

      const { snackBar, resetCardinalities } = apply({ children: [only] });

      expect(only.detail.bbie.cardinalityMax).toBe(1);
      expect(resetCardinalities).toHaveBeenCalledTimes(1);
      expect(snackBar.open).not.toHaveBeenCalled();
    });
  });

  it.each(['reuseBIE', 'removeOverrideReusedBIE', 'overrideBaseReusedBIE', 'useBaseBIE', 'removeBaseBIE', 'createBIEfromThis'] as const)(
    '%s does nothing but say why while there are changes that cannot be saved', action => {
      const component = Object.create(BieEditComponent.prototype) as any;
      Object.defineProperty(component, 'isChanged', { value: true });
      Object.defineProperty(component, 'isValid', { value: false });
      Object.defineProperty(component, 'canEdit', { value: true });
      const snackBar = { open: vi.fn() };
      const updateDetails = vi.fn();
      Object.assign(component, {
        snackBar, updateDetails,
        canReuseBIE: () => true, canRemoveReusedBIE: () => true, canUseBaseBIE: () => true, canRemoveBaseBIE: () => true,
        canCreateBIEFromThis: () => true,
      });

      // With neither a dialog nor a service, going on would fail.
      component[action]({ used: true });

      expect(snackBar.open).toHaveBeenCalled();
      expect(updateDetails).not.toHaveBeenCalled();
    });

  describe.each(['removeReusedBIE', 'retainReusedBIE'] as const)('%s with pending changes', action => {
    function setUp(isChanged: boolean, isValid: boolean) {
      const calls: string[] = [];
      const component = Object.create(BieEditComponent.prototype);
      Object.defineProperty(component, 'isChanged', { value: isChanged });
      Object.defineProperty(component, 'isValid', { value: isValid });
      const confirm = {
        newConfig: () => ({ data: {} }),
        open: vi.fn(() => ({ afterClosed: () => of(true) }))
      };
      const snackBar = { open: vi.fn() };
      Object.assign(component, {
        canRemoveReusedBIE: () => true,
        confirmDialogService: confirm,
        snackBar,
        topLevelAsbiepId: 1,
        updateDetails: (_include: any, callback: () => void) => {
          calls.push('save');
          callback();
        },
        service: {
          [action]: () => {
            calls.push(action);
            return of(undefined);
          }
        },
        reloadTree: () => calls.push('reload')
      });
      component[action]({ parents: [], asbieHashPath: 'hash' });
      return { calls, confirm, snackBar };
    }

    it('saves them before the tree is reloaded', () => {
      expect(setUp(true, true).calls).toEqual(['save', action, 'reload']);
    });

    it('does not go on when they are invalid', () => {
      const { calls, confirm, snackBar } = setUp(true, false);

      expect(calls).toEqual([]);
      expect(confirm.open).not.toHaveBeenCalled();
      expect(snackBar.open).toHaveBeenCalled();
    });
  });

  it('checks nillable only on the children whose Nillable checkbox could be changed', () => {
    function child(bccpNillable: boolean, baseNillable?: boolean): any {
      return {
        bieType: 'BBIEP', used: true, inherited: baseNillable !== undefined,
        detail: { bccp: { nillable: bccpNillable }, bbie: { nillable: false }, base: { bbie: { nillable: baseNillable } } }
      };
    }

    const children = [child(true), child(false), child(true, true), child(true, false)];
    const component = Object.create(BieEditComponent.prototype);
    Object.assign(component, {
      dataSource: { loadDetails: (node: any, callback: (n: any) => void) => callback(node) },
      asBbiepDetail: (node: any) => node.detail
    });

    component.checkNillableOnChildBCCs({ children });

    expect(children.map(e => e.detail.bbie.nillable)).toEqual([true, false, false, true]);
  });

  it('does not allow a max-zero component to be selected, including in Inverse Mode', () => {
    const isUsable = BieEditComponent.prototype.isUsable;
    const node: any = {
      cardinalityMax: 0,
      required: false,
      inverseMode: true,
      used: undefined,
      inherited: false,
      locked: false,
      isCycle: false
    };

    expect(isUsable.call({ canEdit: true, used: () => true }, node)).toBe(false);
    node.cardinalityMax = -1;
    expect(isUsable.call({ canEdit: true, used: () => true }, node)).toBe(true);
  });
});

/**
 * Issue #1610 (parity with the OpenAPI Document editor's #1610 banner): the BIE-root "OpenAPI Document
 * Information" panel warns, per binding card, that a DELETE Request body is ignored when that binding's
 * owning OpenAPI Document targets OpenAPI 3.0.x. The check is pure, so bind the prototype method to a
 * minimal `this` and a plain binding bag (no Angular wiring required). The warning is read-only on the
 * BIE screen — the OpenAPI Version itself is changed on the OpenAPI Document screen.
 */
function deleteBodyIgnored(verb: string, messageBody: string, openAPIVersion: any): boolean {
  const ctx: any = { isOasBindingDeleteBodyIgnored: BieEditComponent.prototype.isOasBindingDeleteBodyIgnored };
  return ctx.isOasBindingDeleteBodyIgnored({ verb, messageBody, openAPIVersion });
}

describe('BieEditComponent.isOasBindingDeleteBodyIgnored (#1610 per-card warning)', () => {
  it('is true for a DELETE + Request binding whose document targets 3.0.3', () => {
    expect(deleteBodyIgnored('DELETE', 'Request', '3.0.3')).toBe(true);
  });

  it('is false for the SAME binding when the document targets 3.1.1 (the body is honored)', () => {
    expect(deleteBodyIgnored('DELETE', 'Request', '3.1.1')).toBe(false);
  });

  it('treats any 3.1.x version (e.g. 3.1.0, padded) as honored', () => {
    expect(deleteBodyIgnored('DELETE', 'Request', '3.1.0')).toBe(false);
    expect(deleteBodyIgnored('DELETE', 'Request', '  3.1.1 ')).toBe(false);
  });

  it('is false for a DELETE + Response binding on 3.0.3 (only a Request body is dropped)', () => {
    expect(deleteBodyIgnored('DELETE', 'Response', '3.0.3')).toBe(false);
  });

  it('is false for a non-DELETE Request binding on 3.0.3 (e.g. POST)', () => {
    expect(deleteBodyIgnored('POST', 'Request', '3.0.3')).toBe(false);
  });

  it('warns when the version is missing/blank (not a 3.1 prefix)', () => {
    expect(deleteBodyIgnored('DELETE', 'Request', '')).toBe(true);
    expect(deleteBodyIgnored('DELETE', 'Request', undefined)).toBe(true);
  });
});

function businessContext(businessContextId: number, name: string): BusinessContext {
  return { businessContextId, name, guid: 'bc-' + businessContextId } as BusinessContext;
}

describe('BieEditComponent business context assignment', () => {
  function businessContextCtx(overrides: any = {}): any {
    const ctx: any = {
      topLevelAsbiepId: 1001,
      businessContexts: [businessContext(1, 'Shared Context')],
      allBusinessContexts: [
        businessContext(1, 'Shared Context'),
        businessContext(2, 'Shared Context'),
        businessContext(3, 'Trading Partner')
      ],
      businessContextUpdating: false,
      businessContextCtrl: { setValue: vi.fn() },
      businessContextInput: { nativeElement: { value: 'Shared Context' } },
      bizCtxService: {
        assign: vi.fn(),
        unassign: vi.fn()
      },
      snackBar: { open: vi.fn() },
      ...overrides
    };
    ctx._filter = BieEditComponent.prototype._filter;
    ctx.addBusinessContext = BieEditComponent.prototype.addBusinessContext;
    ctx.removeBusinessContext = BieEditComponent.prototype.removeBusinessContext;
    return ctx;
  }

  it('filters already assigned business contexts by id, not by name', () => {
    const ctx = businessContextCtx();

    expect(ctx._filter().map((e: BusinessContext) => e.businessContextId)).toEqual([2, 3]);
    expect(ctx._filter('Shared').map((e: BusinessContext) => e.businessContextId)).toEqual([2]);
  });

  it('sets the updating flag while an assignment request is in flight', () => {
    const selected = businessContext(2, 'Shared Context');
    const assignment$ = new Subject<void>();
    const ctx = businessContextCtx();
    ctx.bizCtxService.assign.mockReturnValue(assignment$);

    ctx.addBusinessContext({ option: { value: selected } });

    expect(ctx.bizCtxService.assign).toHaveBeenCalledWith(1001, selected);
    expect(ctx.businessContextUpdating).toBe(true);
    expect(ctx.businessContexts.map((e: BusinessContext) => e.businessContextId)).toEqual([1]);

    assignment$.next();

    expect(ctx.businessContexts.map((e: BusinessContext) => e.businessContextId)).toEqual([1, 2]);
    expect(ctx.businessContextUpdating).toBe(false);
    expect(ctx.businessContextInput.nativeElement.value).toBe('');
    expect(ctx.businessContextCtrl.setValue).toHaveBeenCalledWith(null);
    expect(ctx.snackBar.open).toHaveBeenCalledWith('Updated', '', { duration: 3000 });
  });

  it('ignores duplicate assignment requests for the same business context id', () => {
    const ctx = businessContextCtx();

    ctx.addBusinessContext({ option: { value: businessContext(1, 'Shared Context') } });

    expect(ctx.bizCtxService.assign).not.toHaveBeenCalled();
    expect(ctx.businessContexts.map((e: BusinessContext) => e.businessContextId)).toEqual([1]);
  });

  it('does not unassign the last remaining business context', () => {
    const ctx = businessContextCtx();

    ctx.removeBusinessContext(ctx.businessContexts[0]);

    expect(ctx.bizCtxService.unassign).not.toHaveBeenCalled();
    expect(ctx.businessContexts.map((e: BusinessContext) => e.businessContextId)).toEqual([1]);
    expect(ctx.businessContextUpdating).toBe(false);
  });

  it('unassigns a non-last business context and removes it from the chip list on success', () => {
    const unassign$ = new Subject<void>();
    const ctx = businessContextCtx({
      businessContexts: [businessContext(1, 'Shared Context'), businessContext(2, 'Trading Partner')]
    });
    ctx.bizCtxService.unassign.mockReturnValue(unassign$);

    ctx.removeBusinessContext(businessContext(1, 'Shared Context'));

    expect(ctx.bizCtxService.unassign).toHaveBeenCalledWith(1001,
      expect.objectContaining({ businessContextId: 1 }));
    expect(ctx.businessContextUpdating).toBe(true);

    unassign$.next();

    expect(ctx.businessContexts.map((e: BusinessContext) => e.businessContextId)).toEqual([2]);
    expect(ctx.businessContextUpdating).toBe(false);
    expect(ctx.snackBar.open).toHaveBeenCalledWith('Updated', '', { duration: 3000 });
  });

  it('resets the updating flag and does not append the context when the assign request errors', () => {
    const assignment$ = new Subject<void>();
    const ctx = businessContextCtx();
    ctx.bizCtxService.assign.mockReturnValue(assignment$);

    ctx.addBusinessContext({ option: { value: businessContext(2, 'Shared Context') } });
    expect(ctx.businessContextUpdating).toBe(true);

    assignment$.error(new Error('assign failed'));

    expect(ctx.businessContextUpdating).toBe(false);
    expect(ctx.businessContexts.map((e: BusinessContext) => e.businessContextId)).toEqual([1]);
  });
});

/**
 * Issue #1312: a non-owner may open a WIP BIE read-only (access === 'CanView'), like QA/Production.
 * The editor keys read-only vs editable entirely off the backend-returned `state` + `access`, so these
 * pure predicates/handlers are testable by binding the prototype members to a minimal fake `this`.
 */
describe('BieEditComponent #1312 read-only WIP view', () => {
  const isReadOnlyWipViewer = (state: string, access: string, isAdmin = false): boolean =>
    Object.getOwnPropertyDescriptor(BieEditComponent.prototype, 'isReadOnlyWipViewer')!.get!
      .call({ state, access, auth: { isAdmin: () => isAdmin } });

  describe('shouldRedirectFromWipEditor (editor-init guard)', () => {
    it('does NOT redirect a non-owner viewing a WIP BIE read-only (CanView)', () => {
      expect(BieEditComponent.shouldRedirectFromWipEditor('WIP', 'CanView', false)).toBe(false);
    });
    it('does NOT redirect the owner (CanEdit)', () => {
      expect(BieEditComponent.shouldRedirectFromWipEditor('WIP', 'CanEdit', false)).toBe(false);
    });
    it('redirects when access is Prohibited or Unprepared', () => {
      expect(BieEditComponent.shouldRedirectFromWipEditor('WIP', 'Prohibited', false)).toBe(true);
      expect(BieEditComponent.shouldRedirectFromWipEditor('WIP', 'Unprepared', false)).toBe(true);
    });
    it('never redirects an administrator', () => {
      expect(BieEditComponent.shouldRedirectFromWipEditor('WIP', 'Prohibited', true)).toBe(false);
    });
    it('does not apply to non-WIP states', () => {
      expect(BieEditComponent.shouldRedirectFromWipEditor('QA', 'CanView', false)).toBe(false);
    });
  });

  describe('isReadOnlyWipViewer', () => {
    it('is true for any non-owner (CanView) viewing a WIP BIE, and only then', () => {
      expect(isReadOnlyWipViewer('WIP', 'CanView')).toBe(true);
      expect(isReadOnlyWipViewer('WIP', 'CanEdit')).toBe(false); // owner
      expect(isReadOnlyWipViewer('QA', 'CanView')).toBe(false);
      expect(isReadOnlyWipViewer('Production', 'CanView')).toBe(false);
    });
    it('does NOT exempt administrators: a non-owner admin also views a WIP BIE read-only', () => {
      expect(isReadOnlyWipViewer('WIP', 'CanView', /* isAdmin */ true)).toBe(true);
      // An owner keeps editing regardless of the admin role (access === 'CanEdit').
      expect(isReadOnlyWipViewer('WIP', 'CanEdit', /* isAdmin */ true)).toBe(false);
    });
  });

  it('copyToDefinition is a no-op for a read-only WIP viewer (isEditable === false)', () => {
    const copyToDefinition = BieEditComponent.prototype.copyToDefinition;
    const target: any = { definition: 'original' };
    // Read-only viewer: isEditable(selectedNode) is false, so nothing is copied.
    copyToDefinition.call({ selectedNode: {}, isEditable: () => false, snackBar: { open: vi.fn() } },
      'copied', target);
    expect(target.definition).toBe('original');
    // Owner/editor: isEditable true, so the copy proceeds.
    const snackBar = { open: vi.fn() };
    copyToDefinition.call({ selectedNode: {}, isEditable: () => true, snackBar }, 'copied', target);
    expect(target.definition).toBe('copied');
    expect(snackBar.open).toHaveBeenCalled();
  });

  it('isBusinessContextRemovable is false for a read-only WIP viewer even with multiple contexts', () => {
    const get = Object.getOwnPropertyDescriptor(BieEditComponent.prototype, 'isBusinessContextRemovable')!.get!;
    expect(get.call({isReadOnlyWipViewer: false, businessContextUpdating: false,
      businessContexts: [businessContext(1, 'A'), businessContext(2, 'B')]})).toBe(true);
    expect(get.call({isReadOnlyWipViewer: true, businessContextUpdating: false,
      businessContexts: [businessContext(1, 'A'), businessContext(2, 'B')]})).toBe(false);
  });

  it('isBusinessTermEditable is false for a read-only WIP viewer', () => {
    const editable = BieEditComponent.prototype.isBusinessTermEditable;
    const node: any = { used: true, locked: false, isCycle: false };
    expect(editable.call({ isReadOnlyWipViewer: false }, node)).toBe(true);
    expect(editable.call({ isReadOnlyWipViewer: true }, node)).toBe(false);
  });

  it('addBusinessContext / removeBusinessContext are no-ops for a read-only WIP viewer', () => {
    const bizCtxService = { assign: vi.fn(), unassign: vi.fn() };
    const ctx: any = {
      isReadOnlyWipViewer: true,
      businessContextUpdating: false,
      businessContexts: [businessContext(1, 'A'), businessContext(2, 'B')],
      bizCtxService,
      topLevelAsbiepId: 1001,
      addBusinessContext: BieEditComponent.prototype.addBusinessContext,
      removeBusinessContext: BieEditComponent.prototype.removeBusinessContext
    };

    ctx.addBusinessContext({ option: { value: businessContext(3, 'C') } });
    ctx.removeBusinessContext(businessContext(1, 'A'));

    expect(bizCtxService.assign).not.toHaveBeenCalled();
    expect(bizCtxService.unassign).not.toHaveBeenCalled();
  });
});

/**
 * Issue #1755: warn before an "Used" un-check clears descendants. The un-check guard is pure enough
 * to test by binding the prototype method to a plain fake `this` (no Angular wiring), matching the
 * fixtures used above. The dialog fires ONLY when un-checking would actually clear a used descendant
 * (hasUsedDescendant), not merely because the node is expandable; children lazy-load, so the guard
 * materializes them on demand. We still keep the message generic (no count/list of affected fields).
 */
describe('BieEditComponent.toggleTreeUsed un-check guard (#1755)', () => {
  function leaf(name: string, used: boolean): any {
    return { name, used, inverseMode: false, expandable: false, isGroup: false, children: [] };
  }

  function toggleCtx(overrides: any = {}): any {
    const afterClosed$ = overrides.afterClosed$ ?? of(true);
    const dialogConfig = { data: {} };
    const ctx: any = {
      isUsable: () => true,
      used: BieEditComponent.prototype.used,
      hasUsedDescendant: (BieEditComponent.prototype as any).hasUsedDescendant,
      dataSource: { database: { loadChildren: vi.fn() } },
      assignVersionToVersionIdIfPossible: vi.fn(),
      isVersionIdNode: BieEditComponent.prototype.isVersionIdNode,
      confirmDialogService: {
        newConfig: vi.fn().mockReturnValue(dialogConfig),
        open: vi.fn().mockReturnValue({ afterClosed: () => afterClosed$ })
      },
      _dialogConfig: dialogConfig,
      ...overrides
    };
    ctx.toggleTreeUsed = BieEditComponent.prototype.toggleTreeUsed;
    return ctx;
  }

  it('does nothing when the node is not usable', () => {
    const ctx = toggleCtx({ isUsable: () => false });
    const node: any = { name: 'Messages', used: true, inverseMode: false, expandable: true };

    ctx.toggleTreeUsed(node);

    expect(node.used).toBe(true);
    expect(ctx.confirmDialogService.open).not.toHaveBeenCalled();
    expect(ctx.assignVersionToVersionIdIfPossible).not.toHaveBeenCalled();
  });

  it('checks (used=true) without a dialog and re-assigns the version', () => {
    const ctx = toggleCtx();
    const node: any = { name: 'Messages', used: false, inverseMode: false, expandable: true };

    ctx.toggleTreeUsed(node);

    expect(node.used).toBe(true);
    expect(ctx.confirmDialogService.open).not.toHaveBeenCalled();
    expect(ctx.assignVersionToVersionIdIfPossible).toHaveBeenCalledTimes(1);
  });

  it('un-checks a leaf node (no descendants) silently', () => {
    const ctx = toggleCtx();
    const node: any = { name: 'Message Identifier', used: true, inverseMode: false, expandable: false };

    ctx.toggleTreeUsed(node);

    expect(node.used).toBe(false);
    expect(ctx.confirmDialogService.open).not.toHaveBeenCalled();
  });

  it('opens a simple confirm dialog (no count/list) before un-checking a node with a used descendant', () => {
    const ctx = toggleCtx({ afterClosed$: of(true) });
    const node: any = {name: 'Messages', used: true, inverseMode: false, expandable: true,
      isGroup: false, children: [leaf('Message Identifier', true)]};

    ctx.toggleTreeUsed(node);

    expect(ctx.confirmDialogService.open).toHaveBeenCalledTimes(1);
    const data = ctx._dialogConfig.data;
    expect(data.header).toBe('Unchecking will clear used descendants');
    expect(data.content).toEqual([
      'Unchecking "Messages" will also clear "Used" on its used descendants.',
      'Do you want to continue?'
    ]);
    expect(data.list).toBeUndefined(); // no enumeration
    expect(data.action).toBe('Uncheck anyway');
    // Confirmed => the cascade runs.
    expect(node.used).toBe(false);
  });

  it('leaves the tree untouched when the user cancels the dialog', () => {
    const ctx = toggleCtx({ afterClosed$: of(false) });
    const node: any = {name: 'Messages', used: true, inverseMode: false, expandable: true,
      isGroup: false, children: [leaf('Message Identifier', true)]};

    ctx.toggleTreeUsed(node);

    expect(ctx.confirmDialogService.open).toHaveBeenCalledTimes(1);
    expect(node.used).toBe(true); // model unchanged
    expect(ctx.assignVersionToVersionIdIfPossible).not.toHaveBeenCalled();
  });

  it('restores the clicked checkbox on cancel (mat-checkbox already flipped itself visually)', () => {
    const ctx = toggleCtx({ afterClosed$: of(false) });
    const node: any = {name: 'Messages', used: true, inverseMode: false, expandable: true,
      isGroup: false, children: [leaf('Message Identifier', true)]};
    // Material toggled the checkbox to unchecked on click; the model stayed true.
    const checkbox: any = { checked: false };

    ctx.toggleTreeUsed(node, undefined, checkbox);

    expect(node.used).toBe(true);
    expect(checkbox.checked).toBe(true); // re-synced to the (unchanged) model value
  });

  it('un-checks a node whose descendants are all unused silently (no dialog) (#1755)', () => {
    const ctx = toggleCtx();
    // Expandable, but every descendant is already un-used, so nothing would be cleared.
    const node: any = {name: 'Messages', used: true, inverseMode: false, expandable: true,
      isGroup: false, children: [leaf('Message Identifier', false), leaf('Note', false)]};

    ctx.toggleTreeUsed(node);

    expect(ctx.confirmDialogService.open).not.toHaveBeenCalled();
    expect(node.used).toBe(false);
  });

  it('materializes collapsed children on demand and warns when a used descendant is found (#1755)', () => {
    const usedChild = leaf('Message Identifier', true);
    const loadChildren = vi.fn().mockImplementation((n: any) => { n.children = [usedChild]; });
    const ctx = toggleCtx({ dataSource: { database: { loadChildren } }, afterClosed$: of(true) });
    // Collapsed: children not loaded yet (empty), so the guard must load them to find the used one.
    const node: any = {name: 'Messages', used: true, inverseMode: false, expandable: true,
      isGroup: false, children: []};

    ctx.toggleTreeUsed(node);

    expect(loadChildren).toHaveBeenCalledWith(node);
    expect(ctx.confirmDialogService.open).toHaveBeenCalledTimes(1);
    expect(node.used).toBe(false);
  });
});

describe('BieEditComponent saves pending edits before a base BIE or reusable BIE operation', () => {
  function ctxFor(): any {
    const ctx: any = {
      isUpdating: false,
      canEdit: true,
      canRemoveBaseBIE: () => true,
      canCreateBIEFromThis: () => true,
      refuseToDropInvalidChanges: () => false,
      toggleTreeUsed: vi.fn(),
      confirmDialogService: {
        newConfig: () => ({ data: {} }),
        open: () => ({ afterClosed: () => of(true) })
      },
      service: { removeBaseBIE: vi.fn().mockReturnValue(of(null)), makeReusableBIE: vi.fn().mockReturnValue(of(null)) },
      reloadTree: vi.fn(),
      snackBar: { openFromComponent: vi.fn() },
      // updateDetails() returns without saving while isUpdating is set, so record the flag it is called with
      updateDetails: vi.fn((_include: any, callbackFn: () => void) => {
        ctx.isUpdatingOnUpdateDetails = ctx.isUpdating;
        callbackFn();
      })
    };
    return ctx;
  }

  const node: any = { used: true, parents: [], asbieHashPath: 'p', topLevelAsbiepId: 1, asccpNode: { manifestId: 2 } };

  it('Remove Base BIE calls updateDetails with the updating flag cleared', () => {
    const ctx = ctxFor();

    BieEditComponent.prototype.removeBaseBIE.call(ctx, node);

    expect(ctx.isUpdatingOnUpdateDetails).toBe(false);
    expect(ctx.service.removeBaseBIE).toHaveBeenCalled();
  });

  it('Make BIE reusable calls updateDetails with the updating flag cleared', () => {
    const ctx = ctxFor();

    BieEditComponent.prototype.createBIEfromThis.call(ctx, node);

    expect(ctx.isUpdatingOnUpdateDetails).toBe(false);
    expect(ctx.service.makeReusableBIE).toHaveBeenCalled();
  });
});

/**
 * A developer sees the business terms assigned to a node in the BIE editor but cannot assign, edit or remove them: a node
 * that an end user may edit is not editable for a developer, and the panel is drawn for them when the feature is on.
 */
describe('BieEditComponent business term editing', () => {
  const editable = (ctx: object, node: any) => BieEditComponent.prototype.isBusinessTermEditable.call(ctx, node);
  const usedNode: any = { used: true, locked: false, isCycle: false };

  it('lets an end user edit the business terms of a used node', () => {
    expect(editable({ isDeveloper: false, isReadOnlyWipViewer: false }, usedNode)).toBe(true);
  });

  it('does not let a developer edit them, on a node that an end user may', () => {
    expect(editable({ isDeveloper: true, isReadOnlyWipViewer: false }, usedNode)).toBe(false);
  });

  it('does not let a viewer of a WIP BIE who is not its owner edit them', () => {
    expect(editable({ isDeveloper: false, isReadOnlyWipViewer: true }, usedNode)).toBe(false);
  });

  it('does not edit them on a node that is not used, locked or in a cycle', () => {
    const ctx = { isDeveloper: false, isReadOnlyWipViewer: false };
    expect(editable(ctx, { ...usedNode, used: false })).toBe(false);
    expect(editable(ctx, { ...usedNode, locked: true })).toBe(false);
    expect(editable(ctx, { ...usedNode, isCycle: true })).toBe(false);
    expect(editable(ctx, undefined)).toBe(false);
  });
});

describe('BieEditComponent keeps the state buttons disabled while a state change or discard runs', () => {
  function ctxFor(selection: any, request$: any) {
    const ctx: any = {
      isUpdating: false,
      rootNode: { topLevelAsbiepId: 1 },
      topLevelAsbiepId: 1,
      stateTransitionFlowService: { requestDependencySelection: vi.fn().mockReturnValue(of(selection)) },
      service: { setState: vi.fn().mockReturnValue(request$), discard: vi.fn().mockReturnValue(request$) },
      snackBar: { open: vi.fn() },
      router: { navigateByUrl: vi.fn() },
      openStateUpdateErrorDialog: vi.fn()
    };
    return ctx;
  }
  const selection = { topLevelAsbiepIds: [], codeListManifestIds: [] };

  it('Update state is still updating while setState has not answered', () => {
    const ctx = ctxFor(selection, new Subject<any>());
    BieEditComponent.prototype.updateState.call(ctx, 'QA');
    expect(ctx.service.setState).toHaveBeenCalled();
    expect(ctx.isUpdating).toBe(true);
  });

  it('Discard is still updating while discard has not answered', () => {
    const ctx = ctxFor(selection, new Subject<any>());
    BieEditComponent.prototype.discard.call(ctx);
    expect(ctx.service.discard).toHaveBeenCalled();
    expect(ctx.isUpdating).toBe(true);
  });

  it('a cancelled selection clears the flag without a request', () => {
    const ctx = ctxFor(undefined, new Subject<any>());
    BieEditComponent.prototype.updateState.call(ctx, 'QA');
    expect(ctx.service.setState).not.toHaveBeenCalled();
    expect(ctx.isUpdating).toBe(false);
  });
});

describe('BieEditComponent reuse location link', () => {
  const proto = BieEditComponent.prototype;

  /** Opens the link of the Reuse Report as the editor does, and returns the node that gets selected. */
  function follow(displayPath: string, escapePlus = true): string {
    const link = BieReportComponent.prototype.getRouteLink.call({},
      { reusingTopLevelAsbiepId: 12, displayPath } as any);
    const raw = link.substring(link.indexOf('?q=') + 3);
    // The router turns an unescaped '+' of a query string into a space.
    const q = escapePlus ? raw : raw.replace(/\+/g, ' ');
    let selected: any;
    const ctx: any = {
      dataSource: {
        data: ['Acknowledge Expense Report', 'Application Area', 'Data Area', 'Expense Report']
          .map(name => ({ name })),
        expand: () => {
        }
      },
      treeViewport: {scrollToNode: () => {
        }},
      onClick: (node: any) => selected = node
    };
    proto.goToPath.call(ctx, proto.decodeReusePath.call(ctx, q), '/');
    return selected.name;
  }

  it('selects the node where the other BIE is reused', () => {
    expect(follow('/Acknowledge Expense Report/Data Area')).toBe('Data Area');
  });

  it('reads a base64 value whose plus sign the router turned into a space', () => {
    // The base64 of this path holds a '+'.
    const displayPath = '/Acknowledge Expense Report/Data Area/>>>';
    expect(btoa(displayPath)).toContain('+');
    expect(follow(displayPath, false)).toBe('Data Area');
  });

  it('ignores a missing or unreadable q parameter', () => {
    expect(proto.decodeReusePath.call({}, null)).toBe('');
    expect(proto.decodeReusePath.call({}, '////')).toBe('');
  });
});

describe('BieEditComponent Cardinality Max validator', () => {
  function maxControl(cardinalityMin: number): any {
    const bbie = { cardinalityMin, cardinalityMax: 1 };
    const node: any = { used: true, locked: false, inherited: false };
    const ctx: any = {
      selectedNode: node,
      isEditable: () => true,
      nonWhitespaceValidator: (BieEditComponent.prototype as any).nonWhitespaceValidator,
      isAsbiepDetail: () => false,
      isBbiepDetail: () => true,
      isBbieScDetail: () => false,
      asBbiepDetail: () => ({ bbie, bcc: { cardinality: { max: 1 } } }),
      _setCardinalityMinFormControl: () => {}
    };
    (BieEditComponent.prototype as any)._setCardinalityMaxFormControl.call(ctx, node);
    return { control: ctx.bieCardinalityMax, bbie };
  }

  it('rejects 0 while the minimum is 1 and keeps it out of the node', () => {
    const { control, bbie } = maxControl(1);
    control.setValue('0');
    expect(control.valid).toBe(false);
    expect(bbie.cardinalityMax).toBe(1);
  });

  it('accepts 0 when the minimum is 0', () => {
    const { control, bbie } = maxControl(0);
    control.setValue('0');
    expect(control.valid).toBe(true);
    expect(bbie.cardinalityMax).toBe(0);
  });
});

describe('BieEditComponent Version Sync (#844)', () => {
  function versionIdNode(overrides: any = {}): any {
    const bbie = {
      fixedOrDefault: 'none',
      fixedValue: '',
      defaultValue: '',
      ...(overrides.bbie || {})
    };
    const detail = {
      isLoaded: overrides.isLoaded ?? true,
      bbie,
      base: overrides.base
    };
    return {
      level: 1,
      used: overrides.used ?? true,
      bieType: 'BBIEP',
      name: overrides.name ?? 'Version Identifier',
      entityType: overrides.entityType ?? 'Attribute',
      detail
    };
  }

  function syncCtx(children: any[], overrides: any = {}): any {
    let pendingLoadCallback: ((n: any) => void) | undefined;
    const loadDetails = vi.fn((node: any, cb: (n: any) => void) => {
      if (overrides.deferLoad) {
        pendingLoadCallback = () => {
          node.detail.isLoaded = true;
          cb(node);
        };
      } else {
        node.detail.isLoaded = true;
        cb(node);
      }
    });
    const ctx: any = {
      rootNode: { version: overrides.version ?? '' },
      versionSyncHint: '',
      _loadingVersionIdDetail: false,
      _pendingVersionSync: false,
      _pendingVersionSyncNotify: 'hint',
      _onVersionIdLoadedCallbacks: [],
      snackBar: { open: vi.fn() },
      isEditable: vi.fn(() => overrides.editable ?? true),
      dataSource: {
        data: [{ children }],
        loadDetails
      },
      isVersionIdNode: BieEditComponent.prototype.isVersionIdNode,
      asBbiepDetail: (n: any) => n.detail,
      assignVersionToVersionIdIfPossible: BieEditComponent.prototype.assignVersionToVersionIdIfPossible,
      _applyVersionToLoadedVersionIdNode: (BieEditComponent.prototype as any)._applyVersionToLoadedVersionIdNode,
      flushLoad: () => pendingLoadCallback && pendingLoadCallback(children[0]),
      ...overrides.extra
    };
    Object.defineProperty(ctx, 'versionIdDetail', {
      get: () => Object.getOwnPropertyDescriptor(BieEditComponent.prototype, 'versionIdDetail')!.get!.call(ctx)
    });
    return ctx;
  }

  it('case 1: does nothing when the BIE has no Version Identifier direct child', () => {
    const otherChild = versionIdNode({ name: 'Release Identifier', used: true });
    const ctx = syncCtx([otherChild], { version: '1.0' });

    ctx.assignVersionToVersionIdIfPossible(undefined, 'hint');

    expect(otherChild.detail.bbie.fixedValue).toBe('');
    expect(ctx.versionSyncHint).toBe('');
    expect(ctx.snackBar.open).not.toHaveBeenCalled();
    expect(ctx.dataSource.loadDetails).not.toHaveBeenCalled();
  });

  it('case 2.1 (loaded): immediately applies Fixed Value and sets mat-hint without snackbar', () => {
    const node = versionIdNode({ used: true, isLoaded: true });
    const ctx = syncCtx([node], { version: '1.2' });

    ctx.assignVersionToVersionIdIfPossible(undefined, 'hint');

    expect(node.detail.bbie.fixedOrDefault).toBe('fixed');
    expect(node.detail.bbie.fixedValue).toBe('1.2');
    expect(node.detail.bbie.defaultValue).toBe('');
    expect(ctx.versionSyncHint).toBe('Synchronized with \'Version Identifier\' fixed value.');
    expect(ctx.snackBar.open).not.toHaveBeenCalled();
  });

  it('case 2.1 (unloaded): loads details once across rapid edits and applies the latest version', () => {
    const node = versionIdNode({ used: true, isLoaded: false });
    const ctx = syncCtx([node], { version: '1', deferLoad: true });

    ctx.assignVersionToVersionIdIfPossible(undefined, 'hint');
    ctx.rootNode.version = '1.2';
    ctx.assignVersionToVersionIdIfPossible(undefined, 'hint');
    ctx.rootNode.version = '1.2.3';
    ctx.assignVersionToVersionIdIfPossible(undefined, 'hint');

    expect(ctx.dataSource.loadDetails).toHaveBeenCalledTimes(1);
    expect(node.detail.bbie.fixedValue).toBe('');

    ctx.flushLoad();

    expect(node.detail.isLoaded).toBe(true);
    expect(node.detail.bbie.fixedOrDefault).toBe('fixed');
    expect(node.detail.bbie.fixedValue).toBe('1.2.3');
    expect(ctx.versionSyncHint).toBe('Synchronized with \'Version Identifier\' fixed value.');
    expect(ctx.snackBar.open).not.toHaveBeenCalled();
  });

  it('case 2.1 (cleared): clears Fixed Value and updates mat-hint when Version becomes empty', () => {
    const node = versionIdNode({ used: true, isLoaded: true, bbie: { fixedOrDefault: 'fixed', fixedValue: '1.0' } });
    const ctx = syncCtx([node], { version: '' });

    ctx.assignVersionToVersionIdIfPossible(undefined, 'hint');

    expect(node.detail.bbie.fixedOrDefault).toBe('none');
    expect(node.detail.bbie.fixedValue).toBe('');
    expect(ctx.versionSyncHint).toBe('Cleared \'Version Identifier\' fixed value.');
    expect(ctx.snackBar.open).not.toHaveBeenCalled();
  });

  it('case 2.2: does not sync while Version Identifier is unused, then syncs with snackbar once Used is enabled', () => {
    const node = versionIdNode({ used: false, isLoaded: false });
    const ctx = syncCtx([node], { version: '2.0' });

    // Editing Version while Version Identifier is unused does nothing.
    ctx.assignVersionToVersionIdIfPossible(undefined, 'hint');
    expect(ctx.dataSource.loadDetails).not.toHaveBeenCalled();
    expect(ctx.versionSyncHint).toBe('');
    expect(ctx.snackBar.open).not.toHaveBeenCalled();

    // Toggling Version Identifier to Used loads details, applies Fixed Value, and shows snackbar.
    node.used = true;
    ctx.assignVersionToVersionIdIfPossible(node, 'snackbar');

    expect(ctx.dataSource.loadDetails).toHaveBeenCalledTimes(1);
    expect(node.detail.bbie.fixedOrDefault).toBe('fixed');
    expect(node.detail.bbie.fixedValue).toBe('2.0');
    expect(ctx.snackBar.open).toHaveBeenCalledWith(
      'Synchronized \'Version\' value with the fixed value.', '', { duration: 3000 });
  });

  it('case 2.2: does nothing when Version Identifier becomes Used while root Version is empty', () => {
    const node = versionIdNode({ used: true, isLoaded: true, bbie: { fixedOrDefault: 'fixed', fixedValue: 'custom' } });
    const ctx = syncCtx([node], { version: '' });

    ctx.assignVersionToVersionIdIfPossible(node, 'snackbar');

    expect(node.detail.bbie.fixedValue).toBe('custom');
    expect(ctx.snackBar.open).not.toHaveBeenCalled();
  });

  it('does not overwrite when the node is not editable or constrained by a base BIE fixed value', () => {
    const readOnlyNode = versionIdNode({ used: true, isLoaded: true });
    const readOnlyCtx = syncCtx([readOnlyNode], { version: '3.0', editable: false });
    readOnlyCtx.assignVersionToVersionIdIfPossible(undefined, 'hint');
    expect(readOnlyNode.detail.bbie.fixedValue).toBe('');
    expect(readOnlyCtx.versionSyncHint).toBe('');

    const inheritedNode = versionIdNode({
      used: true,
      isLoaded: true,
      base: { bbie: { fixedOrDefault: 'fixed', fixedValue: 'base-1.0' } }
    });
    const inheritedCtx = syncCtx([inheritedNode], { version: '3.0' });
    inheritedCtx.assignVersionToVersionIdIfPossible(undefined, 'hint');
    expect(inheritedNode.detail.bbie.fixedValue).toBe('');
    expect(inheritedCtx.versionSyncHint).toBe('');
  });

  describe('onChangeFixedOrDefault warning on Version Identifier', () => {
    function constraintCtx(node: any, version: string, confirmResult: boolean) {
      const dialogConfig: any = { data: {} };
      const ctx: any = {
        selectedNode: node,
        rootNode: { version },
        versionSyncHint: 'Synchronized with \'Version Identifier\' fixed value.',
        _versionIdFixedValueConfirmed: false,
        _confirmingVersionIdConstraint: false,
        isBbiepDetail: () => true,
        isBbieScDetail: () => false,
        asBbiepDetail: () => node.detail,
        isVersionIdNode: BieEditComponent.prototype.isVersionIdNode,
        confirmDialogService: {
          newConfig: vi.fn().mockReturnValue(dialogConfig),
          open: vi.fn().mockReturnValue({ afterClosed: () => of(confirmResult) })
        },
        _applyBbieFixedOrDefault: (BieEditComponent.prototype as any)._applyBbieFixedOrDefault,
        _confirmVersionIdConstraintChange: (BieEditComponent.prototype as any)._confirmVersionIdConstraintChange,
        onChangeFixedOrDefault: BieEditComponent.prototype.onChangeFixedOrDefault,
        onChangeFixedValue: BieEditComponent.prototype.onChangeFixedValue,
        _dialogConfig: dialogConfig
      };
      return ctx;
    }

    it('warns and restores the select when cancelled while top-level Version is set', () => {
      const node = versionIdNode({ used: true, bbie: { fixedOrDefault: 'fixed', fixedValue: '1.0' } });
      const ctx = constraintCtx(node, '1.0', false);
      const select = { value: 'default' };

      ctx.onChangeFixedOrDefault('default', select);

      expect(ctx.confirmDialogService.open).toHaveBeenCalledTimes(1);
      expect(ctx._dialogConfig.data.content.join(' ')).toContain('inconsistent');
      expect(ctx._dialogConfig.data.content.join(' ')).toContain('overwrite');
      expect(node.detail.bbie.fixedOrDefault).toBe('fixed');
      expect(node.detail.bbie.fixedValue).toBe('1.0');
      expect(select.value).toBe('fixed');
    });

    it('applies Default Value and clears fixedValue + hint when confirmed', () => {
      const node = versionIdNode({ used: true, bbie: { fixedOrDefault: 'fixed', fixedValue: '1.0' } });
      const ctx = constraintCtx(node, '1.0', true);
      const select = { value: 'default' };

      ctx.onChangeFixedOrDefault('default', select);

      expect(ctx.confirmDialogService.open).toHaveBeenCalledTimes(1);
      expect(node.detail.bbie.fixedOrDefault).toBe('default');
      expect(node.detail.bbie.fixedValue).toBe('');
      expect(ctx.versionSyncHint).toBe('');
    });

    it('does not warn when top-level Version is empty', () => {
      const node = versionIdNode({ used: true, bbie: { fixedOrDefault: 'fixed', fixedValue: '1.0' } });
      const ctx = constraintCtx(node, '', false);

      ctx.onChangeFixedOrDefault('default');

      expect(ctx.confirmDialogService.open).not.toHaveBeenCalled();
      expect(node.detail.bbie.fixedOrDefault).toBe('default');
      expect(node.detail.bbie.fixedValue).toBe('');
    });

    it('immediately warns on first diverging Fixed Value keystroke and reverts on cancel', () => {
      const node = versionIdNode({ used: true, bbie: { fixedOrDefault: 'fixed', fixedValue: '12345' } });
      const ctx = constraintCtx(node, '12345', false);
      const input = { value: '123456' };

      ctx.onChangeFixedValue('123456', input);

      expect(ctx.confirmDialogService.open).toHaveBeenCalledTimes(1);
      expect(node.detail.bbie.fixedValue).toBe('12345');
      expect(input.value).toBe('12345');
    });

    it('immediately warns on first diverging Fixed Value keystroke, then allows further edits once confirmed', () => {
      const node = versionIdNode({ used: true, bbie: { fixedOrDefault: 'fixed', fixedValue: '12345' } });
      const ctx = constraintCtx(node, '12345', true);
      const input = { value: '123456' };

      ctx.onChangeFixedValue('123456', input);

      expect(ctx.confirmDialogService.open).toHaveBeenCalledTimes(1);
      expect(node.detail.bbie.fixedValue).toBe('123456');
      expect(ctx.versionSyncHint).toBe('');

      // Subsequent edits after confirming do not re-open the dialog.
      ctx.onChangeFixedValue('1234567', input);
      expect(ctx.confirmDialogService.open).toHaveBeenCalledTimes(1);
      expect(node.detail.bbie.fixedValue).toBe('1234567');
    });

    it('re-arms the warning after the Fixed Value is edited back to match top-level Version', () => {
      const node = versionIdNode({ used: true, bbie: { fixedOrDefault: 'fixed', fixedValue: '12345' } });
      const ctx = constraintCtx(node, '12345', true);
      const input = { value: '123456' };

      ctx.onChangeFixedValue('123456', input);
      expect(ctx.confirmDialogService.open).toHaveBeenCalledTimes(1);

      // Returning to match root Version re-arms the guard without warning.
      ctx.onChangeFixedValue('12345', input);
      expect(ctx.confirmDialogService.open).toHaveBeenCalledTimes(1);

      // Diverging again warns immediately.
      ctx.onChangeFixedValue('1234', input);
      expect(ctx.confirmDialogService.open).toHaveBeenCalledTimes(2);
    });
  });
});

describe('BieEditComponent Pattern Test', () => {
  function patternTest(pattern: string | null, value: string) {
    const component: any = { facetPattern: new FormControl(pattern) };
    (BieEditComponent.prototype as any)._setPatternTestFormControl.call(component);
    component.facetPatternTest.setValue(value);
    return component.facetPatternTest;
  }

  it.each([
    ['abc|def', 'abcXYZ'],
    ['abc|def', 'XYZdef'],
    ['[0-9]{3}|N/A', '123456'],
    [String.raw`abc\$`, 'abc$XYZ']
  ])('requires pattern %s to match the whole of %s', (pattern, value) => {
    expect(patternTest(pattern, value).hasError('pattern')).toBe(true);
  });

  it.each([
    ['abc|def', 'abc'],
    ['abc|def', 'def'],
    ['[0-9]{3}|N/A', 'N/A'],
    ['^abc$', 'abc']
  ])('accepts a value that pattern %s matches: %s', (pattern, value) => {
    expect(patternTest(pattern, value).valid).toBe(true);
  });

  it('checks nothing when there is no pattern', () => {
    expect(patternTest(null, 'abc').hasError('pattern')).toBe(false);
  });
});
