import { of } from 'rxjs';
import { BdtDetailComponent } from './bdt-detail.component';

/** Reloading the Data Type page keeps the user's current "Hide Prohibited SCs" choice. */
describe('BdtDetailComponent.reload', () => {
  const reload = (hideProhibited: boolean) => {
    const self = {
      manifestId: 1,
      selectedNode: undefined,
      isUpdating: false,
      dataSource: { data: [], hideProhibited },
      rootNode: { type: 'DT' },
      service: {
        getDtDetails: () => of({ release: { workingRelease: true }, access: 'CanEdit', state: 'WIP' }),
        getGraphNode: () => of({
          graph: {
            nodes: { 'DT-1': { type: 'DT', manifestId: 1, den: 'Test. Type' } },
            edges: {},
          },
        }),
      },
      validation: { markStale: () => {} },
      cardinality: { restore: () => {} },
      auth: { getUserToken: () => ({}) },
      seedRootDetail: () => {},
      onClick: () => {},
    };
    BdtDetailComponent.prototype.reload.call(self as never);
    return self;
  };

  it('keeps Hide Prohibited SCs ticked when it was ticked', () => {
    expect(reload(true).dataSource.hideProhibited).toBe(true);
  });

  it('keeps Hide Prohibited SCs unticked when it was unticked', () => {
    expect(reload(false).dataSource.hideProhibited).toBe(false);
  });
});
