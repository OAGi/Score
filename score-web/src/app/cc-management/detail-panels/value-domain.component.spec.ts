import { BdtDetailComponent } from '../bdt-detail/bdt-detail.component';
import { ValueDomainComponent } from './value-domain.component';

describe('ValueDomainComponent value domain type change', () => {
  function component(kind: 'dt' | 'dtSc') {
    const instance = new ValueDomainComponent();
    instance.kind = kind;
    return instance;
  }

  it('drops the code list when the row becomes an agency ID list', () => {
    const element: any = { type: 'Agency ID List', dtAwdPri: { codeList: { codeListManifestId: 1 } } };
    const instance = component('dt');
    let emitted = 0;
    instance.valueDomainChange.subscribe(() => emitted++);

    instance.onTypeChange(element);

    expect(element.dtAwdPri.codeList).toBeUndefined();
    expect(element.dtAwdPri.agencyIdList).toBeDefined();
    expect(emitted).toBe(1);
  });

  it('drops the agency ID list when a supplementary component row becomes a code list', () => {
    const element: any = { type: 'Code List', dtScAwdPri: { agencyIdList: { agencyIdListManifestId: 1 } } };

    component('dtSc').onTypeChange(element);

    expect(element.dtScAwdPri.agencyIdList).toBeUndefined();
    expect(element.dtScAwdPri.codeList).toBeDefined();
  });
});

describe('BdtDetailComponent unselected value domains', () => {
  const unselected = (list: any[]) => (BdtDetailComponent.prototype as any).hasUnselectedValueDomain(list);

  it('finds a row whose new list has not been picked', () => {
    expect(unselected([{ xbt: { xbtManifestId: 1 } }, { agencyIdList: {} }])).toBe(true);
    expect(unselected([{ codeList: {} }])).toBe(true);
  });

  it('accepts primitives and picked lists', () => {
    expect(unselected([
      { xbt: { xbtManifestId: 1 } }, { codeList: { codeListManifestId: 2 } }, { agencyIdList: { agencyIdListManifestId: 3 } }
    ])).toBe(false);
  });
});
