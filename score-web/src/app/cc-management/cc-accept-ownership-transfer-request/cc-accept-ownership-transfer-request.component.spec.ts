import { NEVER, Observable, of, throwError } from 'rxjs';
import { convertToParamMap } from '@angular/router';
import { CcAcceptOwnershipTransferRequestComponent } from './cc-accept-ownership-transfer-request.component';

describe('CcAcceptOwnershipTransferRequestComponent', () => {
  function pageOf(options: {
    typeOfRoute?: string; idInPath?: string; query?: Record<string, string>; username?: string; admin?: boolean; state?: string;
    /** What the server stored for the token; the page shows this and nothing in the link. */
    request?: { status: string; subjectType: string; subjectId: number; requesterLoginId: string; ownerLoginId: string };
    requestError?: any;
  } = {}) {
    const service = {
      getCoreComponent: vi.fn(() => of({ den: 'Party. Details', state: options.state ?? 'WIP', owner: { loginId: 'Owner' } })),
      transferOwnership: vi.fn((): Observable<{ notificationWarning?: string } | null> => of(null)),
    };
    const request = options.request ??
      { status: 'PENDING', subjectType: options.typeOfRoute ?? 'ACC', subjectId: 9, requesterLoginId: 'asker', ownerLoginId: 'owner' };
    const mail = {
      getOwnershipTransferRequest: vi.fn(() => options.requestError ? throwError(() => options.requestError) : of(request)),
      endOwnershipTransferRequest: vi.fn(() => of(undefined)),
    };
    const router = { navigateByUrl: vi.fn(), navigate: vi.fn() };
    const snackBar = { open: vi.fn() };
    const component = Object.create(
      CcAcceptOwnershipTransferRequestComponent.prototype) as CcAcceptOwnershipTransferRequestComponent;
    Object.assign(component as any, {
      service, mail, router, snackBar,
      auth: { isAdmin: () => !!options.admin, getUserToken: () => ({ username: options.username ?? 'owner' }) },
      route: {
        snapshot: {
          data: { ccType: options.typeOfRoute ?? 'ACC' },
          paramMap: convertToParamMap({ manifestId: options.idInPath ?? '9' }),
          queryParamMap: convertToParamMap(options.query ?? { q: 'tok' })
        }
      },
    });
    return { component, service, mail, router, snackBar };
  }

  it('shows the core component and transfers nothing when it is opened', () => {
    const { component, service } = pageOf();

    component.ngOnInit();

    expect(component.problem).toBeUndefined();
    expect(component.cc.den).toBe('Party. Details');
    expect(component.canAccept).toBe(true);
    expect(service.getCoreComponent).toHaveBeenCalledWith('ACC', 9);
    expect(service.transferOwnership).not.toHaveBeenCalled();
  });

  it('transfers once, to the user of the link, when the owner accepts', () => {
    const { component, service, router } = pageOf();
    component.ngOnInit();

    component.accept();

    expect(service.transferOwnership).toHaveBeenCalledTimes(1);
    // Only who and whether to tell them: the name and the link in the mail are the server's.
    expect(service.transferOwnership).toHaveBeenCalledWith('ACC', 9, 'asker', true);
    expect(router.navigateByUrl).toHaveBeenCalledWith('/core_component');
  });

  it('says so when only the notification e-mail could not be sent', () => {
    const { component, service, snackBar } = pageOf();
    component.ngOnInit();
    service.transferOwnership.mockReturnValue(of({ notificationWarning: 'SMTP is down' }));

    component.accept();

    expect(snackBar.open.mock.calls[0][0]).toBe('Transferred, but the notification e-mail was not sent: SMTP is down');
  });

  it('goes back to the list of data types after a DT', () => {
    const { component, router } = pageOf({ typeOfRoute: 'DT' });
    component.ngOnInit();

    component.cancel();

    expect(router.navigateByUrl).toHaveBeenCalledWith('/data_type');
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
    const { component, mail } = pageOf({ query: { q: 'tok', ccType: 'DT', manifestId: '99', targetLoginId: 'evil' } });

    component.ngOnInit();

    expect(mail.getOwnershipTransferRequest).toHaveBeenCalledWith('tok');
    expect(component.targetLoginId).toBe('asker');
    expect(component.ccType).toBe('ACC');
    expect(component.manifestId).toBe(9);
  });

  it('refuses a request that is about another component than the path or the route of the link', () => {
    for (const request of [
      { status: 'PENDING', subjectType: 'ACC', subjectId: 8, requesterLoginId: 'asker', ownerLoginId: 'owner' },
      { status: 'PENDING', subjectType: 'BCCP', subjectId: 9, requesterLoginId: 'asker', ownerLoginId: 'owner' },
      { status: 'PENDING', subjectType: 'BIE', subjectId: 9, requesterLoginId: 'asker', ownerLoginId: 'owner' }]) {
      const { component, router, service } = pageOf({ request });

      component.ngOnInit();

      expect(router.navigate).toHaveBeenCalledWith(['/request-unavailable'], { queryParams: { reason: 'invalid' }, replaceUrl: true });
      expect(service.getCoreComponent).not.toHaveBeenCalled();
    }
  });

  it('refuses a link with no token without asking the server', () => {
    const { component, router, mail } = pageOf({ query: { ccType: 'ACC', manifestId: '9', targetLoginId: 'asker' } });

    component.ngOnInit();

    expect(router.navigate).toHaveBeenCalledWith(['/request-unavailable'], { queryParams: { reason: 'invalid' }, replaceUrl: true });
    expect(mail.getOwnershipTransferRequest).not.toHaveBeenCalled();
  });

  it('refuses a token that the server does not know or that has expired', () => {
    const { component, router, service } = pageOf({ requestError: { status: 400 } });

    component.ngOnInit();

    expect(router.navigate).toHaveBeenCalledWith(['/request-unavailable'], { queryParams: { reason: 'invalid' }, replaceUrl: true });
    expect(service.getCoreComponent).not.toHaveBeenCalled();
  });

  it('says so when the server does not let the user see the request, and transfers nothing', () => {
    const { component, router, service } = pageOf({ requestError: { status: 403 } });

    component.ngOnInit();

    expect(router.navigate).toHaveBeenCalledWith(['/request-unavailable'], { queryParams: { reason: 'denied' }, replaceUrl: true });
    expect(component.canAccept).toBe(false);
    component.accept();
    expect(service.transferOwnership).not.toHaveBeenCalled();
    expect(service.getCoreComponent).not.toHaveBeenCalled();
  });

  it('gives way to the screen of an answered request, and shows nothing of it', () => {
    const { component, router, service } = pageOf({ request: { status: 'ANSWERED', subjectType: 'ACC', subjectId: 9, requesterLoginId: 'asker', ownerLoginId: 'owner' } });

    component.ngOnInit();

    expect(router.navigate).toHaveBeenCalledWith(['/request-unavailable'], { queryParams: { reason: 'answered' }, replaceUrl: true });
    expect(service.getCoreComponent).not.toHaveBeenCalled();
    expect(component.loading).toBe(false);
    component.accept();
    expect(service.transferOwnership).not.toHaveBeenCalled();
  });

  it('gives way to the screen of a request whose subject has another owner now', () => {
    const { component, router, service } = pageOf({ request: { status: 'OWNER_CHANGED', subjectType: 'ACC', subjectId: 9, requesterLoginId: 'asker', ownerLoginId: 'owner' } });

    component.ngOnInit();

    expect(router.navigate).toHaveBeenCalledWith(['/request-unavailable'], { queryParams: { reason: 'changed' }, replaceUrl: true });
    expect(service.getCoreComponent).not.toHaveBeenCalled();
  });

  it('ends the request once the component is transferred', () => {
    const { component, mail } = pageOf();
    component.ngOnInit();

    component.accept();

    expect(mail.endOwnershipTransferRequest).toHaveBeenCalledWith('tok');
  });

  it('does not let a user who does not own the component accept, unless they are an administrator', () => {
    const other = pageOf({ username: 'someone' });
    other.component.ngOnInit();
    other.component.accept();
    expect(other.service.transferOwnership).not.toHaveBeenCalled();

    const admin = pageOf({ username: 'someone', admin: true });
    admin.component.ngOnInit();
    expect(admin.component.canAccept).toBe(true);
  });

  it('does not accept a core component that is not in the WIP state', () => {
    const { component, service } = pageOf({ state: 'Published' });
    component.ngOnInit();

    component.accept();

    expect(component.canAccept).toBe(false);
    expect(service.transferOwnership).not.toHaveBeenCalled();
  });
});
