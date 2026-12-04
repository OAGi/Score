import { of } from 'rxjs';
import { AccDetailComponent } from './acc-detail.component';

/** Changing the Entity Type of a BCC compares the entity type string, and no longer throws. */
describe('AccDetailComponent.onChangeEntityType', () => {
  const run = (bcc: Record<string, unknown>, confirmResult = true) => {
    const confirmDialogService = {
      newConfig: () => ({ data: {} as Record<string, unknown> }),
      open: vi.fn(() => ({ afterClosed: () => of(confirmResult) })),
    };
    // The entity type that the cardinality inputs are made for, each time they are made.
    const inputsMadeFor: unknown[] = [];
    const nodeDetail = { bcc: { manifestId: 1, ...bcc } };
    const self = {entityTypeChanged: new Map<number, boolean>(), confirmDialogService,
      resetCardinalities: () => inputsMadeFor.push((nodeDetail.bcc as Record<string, unknown>)['entityType'])};
    AccDetailComponent.prototype.onChangeEntityType.call(self, nodeDetail as never);
    return { bcc: nodeDetail.bcc as Record<string, unknown>, confirmDialogService, inputsMadeFor };
  };

  it('asks before clearing the value constraints when switching to Element', () => {
    const { bcc, confirmDialogService } = run({ entityType: 'Element', fixedValue: 'ABC', fixedOrDefault: 'fixed' });
    expect(confirmDialogService.open).toHaveBeenCalled();
    expect(bcc['fixedValue']).toBe('');
    expect(bcc['fixedOrDefault']).toBe('none');
  });

  it('clears the value constraints at once when there are none to lose', () => {
    const { bcc, confirmDialogService } = run({ entityType: 'Element', fixedValue: '', defaultValue: '' });
    expect(confirmDialogService.open).not.toHaveBeenCalled();
    expect(bcc['fixedOrDefault']).toBe('none');
  });

  it('limits the cardinality to 0..1 when switching to Attribute', () => {
    const { bcc } = run({ entityType: 'Attribute', cardinalityMin: 0, cardinalityMax: 5 });
    expect(bcc['cardinalityMax']).toBe(1);
  });

  it.each([
    ['Attribute', { entityType: 'Attribute', cardinalityMin: 0, cardinalityMax: 5 }, true, 'Attribute'],
    ['Element', { entityType: 'Element' }, true, 'Element'],
    ['Element, when the change is cancelled,', { entityType: 'Element', fixedValue: 'ABC' }, false, 'Attribute'],
  ])('makes the cardinality inputs again after a change to %s', (_, change, confirmed, entityType) => {
    const { inputsMadeFor } = run(change, confirmed);
    expect(inputsMadeFor.at(-1)).toBe(entityType);
  });
});
