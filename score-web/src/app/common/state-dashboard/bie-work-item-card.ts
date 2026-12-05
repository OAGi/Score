import { BieListEntry } from '../../bie-management/bie-list/domain/bie-list';
import { WorkItemCard } from './work-item-card.component';

/** The card of a BIE, as the home page shows it: its DEN, its state, its branch, its business contexts, its definition and its version. */
export function bieWorkItemCard(element: BieListEntry): WorkItemCard {
  return {
    type: 'BIE',
    title: element.den,
    link: '/profile_bie/' + element.topLevelAsbiepId,
    state: element.state,
    stateClass: 'bie-state' as const,
    meta: [{ label: 'Branch', value: element.release?.releaseNum }],
    details: [
      { label: 'Business contexts', value: element.businessContextList?.map(e => e.name).join(', ') },
      { label: 'Definition', value: element.definition, placeholder: 'No definition' },
      { label: 'Version', value: element.version },
      { label: 'Remark', value: element.remark }
    ],
    updatedWhen: element.lastUpdated?.when
  };
}
