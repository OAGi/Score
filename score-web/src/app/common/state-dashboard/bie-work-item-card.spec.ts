import { bieWorkItemCard } from './bie-work-item-card';
import { BieListEntry } from '../../bie-management/bie-list/domain/bie-list';

describe('bieWorkItemCard', () => {
  const bie = {
    topLevelAsbiepId: 44, den: 'Purchase Order. Details', state: 'WIP', release: { releaseNum: '10.13.3' },
    businessContextList: [{ name: 'Test' }, { name: 'Sales' }], definition: 'An order.', version: '1.1', remark: 'Keep',
    lastUpdated: { when: '2026-12-03T16:43:10' }
  } as unknown as BieListEntry;

  it('has what the card of the home page shows of a BIE', () => {
    expect(bieWorkItemCard(bie)).toEqual({
      type: 'BIE',
      title: 'Purchase Order. Details',
      link: '/profile_bie/44',
      state: 'WIP',
      stateClass: 'bie-state',
      meta: [{ label: 'Branch', value: '10.13.3' }],
      details: [
        { label: 'Business contexts', value: 'Test, Sales' },
        { label: 'Definition', value: 'An order.', placeholder: 'No definition' },
        { label: 'Version', value: '1.1' },
        { label: 'Remark', value: 'Keep' }
      ],
      updatedWhen: '2026-12-03T16:43:10'
    });
  });

  it('copes with a BIE that has no release, contexts or update', () => {
    const card = bieWorkItemCard({ topLevelAsbiepId: 1, den: 'x', state: 'WIP' } as unknown as BieListEntry);

    expect(card.meta[0].value).toBeUndefined();
    expect(card.details[0].value).toBeUndefined();
    expect(card.updatedWhen).toBeUndefined();
  });
});
