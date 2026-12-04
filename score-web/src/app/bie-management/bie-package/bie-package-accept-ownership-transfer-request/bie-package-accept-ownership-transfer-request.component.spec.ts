import { NEVER, of, throwError } from 'rxjs';
import { convertToParamMap } from '@angular/router';
import { BiePackageAcceptOwnershipTransferRequestComponent } from './bie-package-accept-ownership-transfer-request.component';

describe('BiePackageAcceptOwnershipTransferRequestComponent', () => {
  function pageOf(options: {
    state?: string;
    idInPath?: string; query?: Record<string, string>; username?: string; admin?: boolean;
    /** What the server stored for the token; the page shows this and nothing in the link. */
    request?: { status: string; subjectType: string; subjectId: number; requesterLoginId: string; ownerLoginId: string };
    requestError?: any;
  } = {}) {
    const service = {
      get: vi.fn(() => of({ biePackageId: 5, name: 'Orders', versionId: '1', state: options.state ?? 'WIP', owner: { loginId: 'Owner' } })),
      transferOwnership: vi.fn(() => of(null)),
    };
    const request = options.request ??
      { status: 'PENDING', subjectType: 'BIE_PACKAGE', subjectId: 5, requesterLoginId: 'asker', ownerLoginId: 'owner' };
    const mail = {
      getOwnershipTransferRequest: vi.fn(() => options.requestError ? throwError(() => options.requestError) : of(request)),
      endOwnershipTransferRequest: vi.fn(() => of(undefined)),
    };
    const router = { navigateByUrl: vi.fn(), navigate: vi.fn() };
    const snackBar = { open: vi.fn() };
    const component = Object.create(
      BiePackageAcceptOwnershipTransferRequestComponent.prototype) as BiePackageAcceptOwnershipTransferRequestComponent;
    Object.assign(component as any, {
      service, mail, router, snackBar,
      auth: { isAdmin: () => !!options.admin, getUserToken: () => ({ username: options.username ?? 'owner' }) },
      route: {
        snapshot: {
          paramMap: convertToParamMap({ id: options.idInPath ?? '5' }),
          queryParamMap: convertToParamMap(options.query ?? { q: 'tok' })
        }
      },
    });
    return { component, service, mail, router };
  }

  it('shows the BIE Package and transfers nothing when it is opened', () => {
    const { component, service } = pageOf();

    component.ngOnInit();

    expect(component.problem).toBeUndefined();
    expect(component.biePackage.name).toBe('Orders');
    expect(component.canAccept).toBe(true);
    expect(service.transferOwnership).not.toHaveBeenCalled();
  });

  it('transfers once, to the user of the link, when the owner accepts', () => {
    const { component, service, router } = pageOf();
    component.ngOnInit();

    component.accept();
    component.accept();

    expect(service.transferOwnership).toHaveBeenCalledTimes(1);
    expect(service.transferOwnership.mock.calls[0]).toEqual([5, 'asker', true]);
    expect(router.navigateByUrl).toHaveBeenCalledWith('/bie_package');
  });

  it('does not transfer a second time while the first is being made', () => {
    const { component, service } = pageOf();
    component.ngOnInit();
    service.transferOwnership.mockReturnValue(NEVER as any);

    component.accept();
    component.accept();

    expect(service.transferOwnership).toHaveBeenCalledTimes(1);
  });

  it('shows what the server stored and nothing that the link says besides the token', () => {
    const { component, mail } = pageOf({ query: { q: 'tok', targetLoginId: 'evil', biePackageId: '99' } });

    component.ngOnInit();

    expect(mail.getOwnershipTransferRequest).toHaveBeenCalledWith('tok');
    expect(component.targetLoginId).toBe('asker');
    expect(component.biePackageId).toBe(5);
  });

  it('refuses a request that is about another BIE Package than the path of the link, or about another subject', () => {
    for (const request of [
      { status: 'PENDING', subjectType: 'BIE_PACKAGE', subjectId: 6, requesterLoginId: 'asker', ownerLoginId: 'owner' },
      { status: 'PENDING', subjectType: 'BIE', subjectId: 5, requesterLoginId: 'asker', ownerLoginId: 'owner' }]) {
      const { component, router, service } = pageOf({ request });

      component.ngOnInit();

      expect(router.navigate).toHaveBeenCalledWith(['/request-unavailable'], { queryParams: { reason: 'invalid' }, replaceUrl: true });
      expect(service.get).not.toHaveBeenCalled();
    }
  });

  it('refuses a link with no token without asking the server', () => {
    const { component, router, mail } = pageOf({ query: { biePackageId: '5', targetLoginId: 'asker' } });

    component.ngOnInit();

    expect(router.navigate).toHaveBeenCalledWith(['/request-unavailable'], { queryParams: { reason: 'invalid' }, replaceUrl: true });
    expect(mail.getOwnershipTransferRequest).not.toHaveBeenCalled();
  });

  it('refuses a token that the server does not know or that has expired', () => {
    const { component, router, service } = pageOf({ requestError: { status: 400 } });

    component.ngOnInit();

    expect(router.navigate).toHaveBeenCalledWith(['/request-unavailable'], { queryParams: { reason: 'invalid' }, replaceUrl: true });
    expect(service.get).not.toHaveBeenCalled();
  });

  it('says so when the server does not let the user see the request, and transfers nothing', () => {
    const { component, router, service } = pageOf({ requestError: { status: 403 } });

    component.ngOnInit();

    expect(router.navigate).toHaveBeenCalledWith(['/request-unavailable'], { queryParams: { reason: 'denied' }, replaceUrl: true });
    expect(component.canAccept).toBe(false);
    component.accept();
    expect(service.transferOwnership).not.toHaveBeenCalled();
    expect(service.get).not.toHaveBeenCalled();
  });

  it('gives way to the screen of an answered request, and shows nothing of it', () => {
    const { component, router, service } = pageOf({ request: { status: 'ANSWERED', subjectType: 'BIE_PACKAGE', subjectId: 5, requesterLoginId: 'asker', ownerLoginId: 'owner' } });

    component.ngOnInit();

    expect(router.navigate).toHaveBeenCalledWith(['/request-unavailable'], { queryParams: { reason: 'answered' }, replaceUrl: true });
    expect(service.get).not.toHaveBeenCalled();
    expect(component.loading).toBe(false);
    component.accept();
    expect(service.transferOwnership).not.toHaveBeenCalled();
  });

  it('gives way to the screen of a request whose subject has another owner now', () => {
    const { component, router, service } = pageOf({ request: { status: 'OWNER_CHANGED', subjectType: 'BIE_PACKAGE', subjectId: 5, requesterLoginId: 'asker', ownerLoginId: 'owner' } });

    component.ngOnInit();

    expect(router.navigate).toHaveBeenCalledWith(['/request-unavailable'], { queryParams: { reason: 'changed' }, replaceUrl: true });
    expect(service.get).not.toHaveBeenCalled();
  });

  it('does not let the owner accept a BIE Package that is not in the WIP state, and says why', () => {
    const { component, service } = pageOf({ state: 'Production' });
    component.ngOnInit();

    expect(component.canAccept).toBe(false);
    expect(component.warnings).toEqual([{
      id: 'not-wip', text: "Only a BIE Package in the 'WIP' state can be transferred, and this one is in the 'Production' state."}]);
    component.accept();
    expect(service.transferOwnership).not.toHaveBeenCalled();
  });

  it('lets an administrator accept a BIE Package in any state, as the transfer allows', () => {
    const { component } = pageOf({ state: 'Production', username: 'someone', admin: true });
    component.ngOnInit();

    expect(component.canAccept).toBe(true);
  });

  it('shows the branches of the BIE Package where the card has its branch, and the version ID above the version name', () => {
    const { component, service } = pageOf();
    service.get.mockReturnValue(of({
      biePackageId: 5, name: 'Orders', versionId: 'v1.0', versionName: 'Spring', description: 'All orders', state: 'WIP',
      owner: { loginId: 'Owner' }, releases: [{ releaseNum: '10.12' }, { releaseNum: '10.13.3' }], lastUpdated: { when: '2026-12-03T16:43:18' }
    }));

    component.ngOnInit();

    expect(component.item).toEqual({
      type: 'BIE Package',
      title: 'Orders',
      link: '/bie_package/5',
      state: 'WIP',
      stateClass: 'bie-state',
      meta: [{ label: 'Branch', value: '10.12, 10.13.3' }],
      details: [
        { label: 'Version ID', value: 'v1.0' },
        { label: 'Version name', value: 'Spring' },
        { label: 'Description', value: 'All orders', placeholder: 'No description' }
      ],
      updatedWhen: '2026-12-03T16:43:18'
    });
  });

  it('has no branch to show for a BIE Package without BIEs', () => {
    const { component, service } = pageOf();
    service.get.mockReturnValue(of({ biePackageId: 5, name: 'Orders', versionId: '1', state: 'WIP', owner: { loginId: 'Owner' } }));

    component.ngOnInit();

    expect(component.item.meta).toEqual([{ label: 'Branch', value: '' }]);
  });

  it('ends the request once the BIE Package is transferred', () => {
    const { component, mail } = pageOf();
    component.ngOnInit();

    component.accept();

    expect(mail.endOwnershipTransferRequest).toHaveBeenCalledWith('tok');
  });

  it('does not let a user who does not own the BIE Package accept, unless they are an administrator', () => {
    const other = pageOf({ username: 'someone' });
    other.component.ngOnInit();
    other.component.accept();
    expect(other.component.canTransfer).toBe(false);
    expect(other.service.transferOwnership).not.toHaveBeenCalled();

    const admin = pageOf({ username: 'someone', admin: true });
    admin.component.ngOnInit();
    expect(admin.component.canAccept).toBe(true);
  });
});
