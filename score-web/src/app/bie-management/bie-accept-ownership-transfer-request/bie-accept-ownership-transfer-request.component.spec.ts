import { NEVER, of, throwError } from 'rxjs';
import { convertToParamMap } from '@angular/router';
import { BieAcceptOwnershipTransferRequestComponent } from './bie-accept-ownership-transfer-request.component';
import { BieListEntry } from '../bie-list/domain/bie-list';

describe('BieAcceptOwnershipTransferRequestComponent', () => {
  function pageOf(options: {
    idInPath?: string;
    query?: Record<string, string>;
    /** What the server stored for the token; the page shows this and nothing in the link. */
    request?: { status: string; subjectType: string; subjectId: number; requesterLoginId: string; ownerLoginId: string };
    requestError?: any;
    bie?: Partial<BieListEntry> | null;
    username?: string;
    admin?: boolean;
    lookupError?: any;
  } = {}) {
    const bie = (options.bie === null) ? undefined : {
      topLevelAsbiepId: 5, den: 'Purchase Order. Details', release: { releaseNum: '10.13' }, state: 'WIP',
      owner: { loginId: 'Owner' }, ...options.bie
    } as BieListEntry;
    const service = {
      getBieListByTopLevelAsbiepId: vi.fn(() => options.lookupError ? throwError(() => options.lookupError) : of(bie)),
      transferOwnership: vi.fn(() => of(null)),
    };
    const request = options.request ??
      { status: 'PENDING', subjectType: 'BIE', subjectId: 5, requesterLoginId: 'asker', ownerLoginId: 'owner' };
    const mail = {
      getOwnershipTransferRequest: vi.fn(() => options.requestError ? throwError(() => options.requestError) : of(request)),
      endOwnershipTransferRequest: vi.fn(() => of(undefined)),
    };
    const router = { navigateByUrl: vi.fn(), navigate: vi.fn() };
    const snackBar = { open: vi.fn() };
    const component =
      Object.create(BieAcceptOwnershipTransferRequestComponent.prototype) as BieAcceptOwnershipTransferRequestComponent;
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
    return { component, service, mail, router, snackBar };
  }

  it('shows the BIE and the user and transfers nothing when it is opened', () => {
    const { component, service } = pageOf();

    component.ngOnInit();

    expect(component.problem).toBeUndefined();
    expect(component.bie.den).toBe('Purchase Order. Details');
    expect(component.targetLoginId).toBe('asker');
    expect(component.canAccept).toBe(true);
    expect(service.transferOwnership).not.toHaveBeenCalled();
  });

  it('transfers once, to the user of the link, when the owner accepts', () => {
    const { component, service, router } = pageOf();
    component.ngOnInit();

    component.accept();

    expect(service.transferOwnership).toHaveBeenCalledTimes(1);
    // Only who and whether to tell them: the name and the link in the mail are the server's.
    expect(service.transferOwnership.mock.calls[0]).toEqual([5, 'asker', true]);
    expect(router.navigateByUrl).toHaveBeenCalledWith('/profile_bie');
  });

  it('does not transfer a second time while the first is being made', () => {
    const { component, service } = pageOf();
    component.ngOnInit();
    service.transferOwnership.mockReturnValue(NEVER as any);

    component.accept();
    component.accept();

    expect(service.transferOwnership).toHaveBeenCalledTimes(1);
  });

  it('transfers nothing when it is cancelled', () => {
    const { component, service, router } = pageOf();
    component.ngOnInit();

    component.cancel();

    expect(service.transferOwnership).not.toHaveBeenCalled();
    expect(router.navigateByUrl).toHaveBeenCalledWith('/profile_bie');
  });

  it('shows what the server stored and nothing that the link says besides the token', () => {
    const { component, mail } = pageOf({ query: { q: 'tok', targetLoginId: 'evil', topLevelAsbiepId: '99' } });

    component.ngOnInit();

    expect(mail.getOwnershipTransferRequest).toHaveBeenCalledWith('tok');
    expect(component.targetLoginId).toBe('asker');
    expect(component.topLevelAsbiepId).toBe(5);
  });

  it('refuses a request that is about another BIE than the path of the link, or about another subject', () => {
    for (const request of [
      { status: 'PENDING', subjectType: 'BIE', subjectId: 6, requesterLoginId: 'asker', ownerLoginId: 'owner' },
      { status: 'PENDING', subjectType: 'BIE_PACKAGE', subjectId: 5, requesterLoginId: 'asker', ownerLoginId: 'owner' }]) {
      const { component, router, service } = pageOf({ request });

      component.ngOnInit();

      expect(router.navigate).toHaveBeenCalledWith(['/request-unavailable'], { queryParams: { reason: 'invalid' }, replaceUrl: true });
      expect(service.getBieListByTopLevelAsbiepId).not.toHaveBeenCalled();
      component.accept();
      expect(service.transferOwnership).not.toHaveBeenCalled();
    }
  });

  it('refuses a link with no token without asking the server', () => {
    const { component, router, service, mail } = pageOf({ query: { topLevelAsbiepId: '5', targetLoginId: 'asker' } });

    component.ngOnInit();

    expect(router.navigate).toHaveBeenCalledWith(['/request-unavailable'], { queryParams: { reason: 'invalid' }, replaceUrl: true });
    expect(mail.getOwnershipTransferRequest).not.toHaveBeenCalled();
    component.accept();
    expect(service.transferOwnership).not.toHaveBeenCalled();
  });

  it('refuses a token that the server does not know or that has expired', () => {
    const { component, router, service } = pageOf({ requestError: { status: 400 } });

    component.ngOnInit();

    expect(router.navigate).toHaveBeenCalledWith(['/request-unavailable'], { queryParams: { reason: 'invalid' }, replaceUrl: true });
    expect(component.loading).toBe(false);
    expect(service.getBieListByTopLevelAsbiepId).not.toHaveBeenCalled();
  });

  it('says so when the server does not let the user see the request', () => {
    const { component, router } = pageOf({ requestError: { status: 403 } });

    component.ngOnInit();

    expect(router.navigate).toHaveBeenCalledWith(['/request-unavailable'], { queryParams: { reason: 'denied' }, replaceUrl: true });
    expect(component.canAccept).toBe(false);
  });

  it('transfers nothing when the token is refused, whatever the link says besides it', () => {
    const { component, service } = pageOf({ requestError: { status: 400 }, query: { q: 'forged', targetLoginId: 'evil', topLevelAsbiepId: '5' } });

    component.ngOnInit();
    component.accept();

    expect(service.transferOwnership).not.toHaveBeenCalled();
  });

  it('gives way to the screen of an answered request, and shows nothing of it', () => {
    const { component, router, service } = pageOf({ request: { status: 'ANSWERED', subjectType: 'BIE', subjectId: 5, requesterLoginId: 'asker', ownerLoginId: 'owner' } });

    component.ngOnInit();

    expect(router.navigate).toHaveBeenCalledWith(['/request-unavailable'], { queryParams: { reason: 'answered' }, replaceUrl: true });
    expect(service.getBieListByTopLevelAsbiepId).not.toHaveBeenCalled();
    expect(component.loading).toBe(false);
    component.accept();
    expect(service.transferOwnership).not.toHaveBeenCalled();
  });

  it('gives way to the screen of a request whose subject has another owner now', () => {
    const { component, router, service } = pageOf({ request: { status: 'OWNER_CHANGED', subjectType: 'BIE', subjectId: 5, requesterLoginId: 'asker', ownerLoginId: 'owner' } });

    component.ngOnInit();

    expect(router.navigate).toHaveBeenCalledWith(['/request-unavailable'], { queryParams: { reason: 'changed' }, replaceUrl: true });
    expect(service.getBieListByTopLevelAsbiepId).not.toHaveBeenCalled();
  });

  it('does not let the owner accept a BIE that is not in the WIP state, and says why', () => {
    const { component, service } = pageOf({ bie: { state: 'Production' } });
    component.ngOnInit();

    expect(component.canAccept).toBe(false);
    expect(component.warnings).toEqual([{
      id: 'not-wip', text: "Only a BIE in the 'WIP' state can be transferred, and this one is in the 'Production' state."}]);
    component.accept();
    expect(service.transferOwnership).not.toHaveBeenCalled();
  });

  it('lets an administrator accept a BIE in any state, as the transfer allows', () => {
    const { component } = pageOf({ bie: { state: 'Production' }, username: 'someone', admin: true });
    component.ngOnInit();

    expect(component.canAccept).toBe(true);
    expect(component.warnings).toEqual([]);
  });

  it('tells that the user is not the owner rather than that the state is wrong', () => {
    const { component } = pageOf({ bie: { state: 'Production' }, username: 'someone' });
    component.ngOnInit();

    expect(component.warnings.map(w => w.id)).toEqual(['not-owner']);
  });

  it('ends the request once the BIE is transferred', () => {
    const { component, mail } = pageOf();
    component.ngOnInit();

    component.accept();

    expect(mail.endOwnershipTransferRequest).toHaveBeenCalledWith('tok');
  });

  it('keeps the request when the transfer fails', () => {
    const { component, service, mail } = pageOf();
    component.ngOnInit();
    service.transferOwnership.mockReturnValue(throwError(() => ({ status: 500 })) as any);

    component.accept();

    expect(mail.endOwnershipTransferRequest).not.toHaveBeenCalled();
  });

  it('says so when the BIE is unavailable or cannot be read', () => {
    const missing = pageOf({ bie: null }).component;
    missing.ngOnInit();
    expect(missing.problem).toBe('The requested BIE is unavailable.');

    const forbidden = pageOf({ lookupError: { status: 403 } }).component;
    forbidden.ngOnInit();
    expect(forbidden.problem).toBe('You do not have access permission.');
    expect(forbidden.canAccept).toBe(false);
  });

  it('does not let a user who does not own the BIE accept, unless they are an administrator', () => {
    const other = pageOf({ username: 'someone' });
    other.component.ngOnInit();
    expect(other.component.canTransfer).toBe(false);
    other.component.accept();
    expect(other.service.transferOwnership).not.toHaveBeenCalled();

    const admin = pageOf({ username: 'someone', admin: true });
    admin.component.ngOnInit();
    expect(admin.component.canAccept).toBe(true);
  });

  it('compares the login ids of the owner and of the user without regard to case', () => {
    const { component } = pageOf({ username: 'OWNER', bie: { owner: { loginId: 'owner' } as any } });

    component.ngOnInit();

    expect(component.canTransfer).toBe(true);
  });

  it('can be tried again when the transfer fails', () => {
    const { component, service, router } = pageOf();
    component.ngOnInit();
    service.transferOwnership.mockReturnValue(throwError(() => ({ status: 500 })) as any);

    component.accept();

    expect(component.busy).toBe(false);
    expect(router.navigateByUrl).not.toHaveBeenCalled();
  });

  it('says that the BIE is transferred, and why the notification was not sent, when only the e-mail failed', () => {
    const { component, service, router, snackBar } = pageOf();
    component.ngOnInit();
    service.transferOwnership.mockReturnValue(of({ notificationWarning: 'No e-mail address.' }) as any);

    component.accept();

    expect(snackBar.open).toHaveBeenCalledWith(
      'Transferred, but the notification e-mail was not sent: No e-mail address.', '', { duration: 8000 });
    expect(router.navigateByUrl).toHaveBeenCalledWith('/profile_bie');
  });

  it('says only \'Transferred\' when the notification was sent', () => {
    const { component, snackBar } = pageOf();
    component.ngOnInit();

    component.accept();

    expect(snackBar.open).toHaveBeenCalledWith('Transferred', '', { duration: 3000 });
  });
});
