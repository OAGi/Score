import {NEVER, of, throwError} from 'rxjs';
import {convertToParamMap} from '@angular/router';
import {BieAcceptOwnershipTransferRequestComponent} from './bie-accept-ownership-transfer-request.component';
import {BieListEntry} from '../bie-list/domain/bie-list';

describe('BieAcceptOwnershipTransferRequestComponent', () => {
  function pageOf(options: {
    idInPath?: string;
    query?: Record<string, string>;
    bie?: Partial<BieListEntry> | null;
    username?: string;
    admin?: boolean;
    lookupError?: any;
  } = {}) {
    const bie = (options.bie === null) ? undefined : {
      topLevelAsbiepId: 5, den: 'Purchase Order. Details', release: {releaseNum: '10.13'},
      owner: {loginId: 'Owner'}, ...options.bie
    } as BieListEntry;
    const service = {
      getBieListByTopLevelAsbiepId: vi.fn(() => options.lookupError ? throwError(() => options.lookupError) : of(bie)),
      transferOwnership: vi.fn(() => of(null)),
    };
    const router = {navigateByUrl: vi.fn()};
    const snackBar = {open: vi.fn()};
    const component =
      Object.create(BieAcceptOwnershipTransferRequestComponent.prototype) as BieAcceptOwnershipTransferRequestComponent;
    Object.assign(component as any, {
      service, router, snackBar,
      auth: {isAdmin: () => !!options.admin, getUserToken: () => ({username: options.username ?? 'owner'})},
      route: {
        snapshot: {
          paramMap: convertToParamMap({id: options.idInPath ?? '5'}),
          queryParamMap: convertToParamMap(options.query ?? {topLevelAsbiepId: '5', targetLoginId: 'asker'})
        }
      },
    });
    return {component, service, router, snackBar};
  }

  it('shows the BIE and the user and transfers nothing when it is opened', () => {
    const {component, service} = pageOf();

    component.ngOnInit();

    expect(component.problem).toBeUndefined();
    expect(component.bie.den).toBe('Purchase Order. Details');
    expect(component.targetLoginId).toBe('asker');
    expect(component.canAccept).toBe(true);
    expect(service.transferOwnership).not.toHaveBeenCalled();
  });

  it('transfers once, to the user of the link, when the owner accepts', () => {
    const {component, service, router} = pageOf();
    component.ngOnInit();

    component.accept();

    expect(service.transferOwnership).toHaveBeenCalledTimes(1);
    const [id, target, notify, parameters] = service.transferOwnership.mock.calls[0] as any[];
    expect([id, target, notify]).toEqual([5, 'asker', true]);
    expect(parameters.bie_name).toBe('Purchase Order. Details');
    expect(router.navigateByUrl).toHaveBeenCalledWith('/profile_bie');
  });

  it('does not transfer a second time while the first is being made', () => {
    const {component, service} = pageOf();
    component.ngOnInit();
    service.transferOwnership.mockReturnValue(NEVER as any);

    component.accept();
    component.accept();

    expect(service.transferOwnership).toHaveBeenCalledTimes(1);
  });

  it('transfers nothing when it is cancelled', () => {
    const {component, service, router} = pageOf();
    component.ngOnInit();

    component.cancel();

    expect(service.transferOwnership).not.toHaveBeenCalled();
    expect(router.navigateByUrl).toHaveBeenCalledWith('/profile_bie');
  });

  it('refuses a link whose path names another BIE than its query', () => {
    const {component, service} = pageOf({idInPath: '9'});

    component.ngOnInit();

    expect(component.problem).toContain('two different BIEs');
    expect(service.getBieListByTopLevelAsbiepId).not.toHaveBeenCalled();
    component.accept();
    expect(service.transferOwnership).not.toHaveBeenCalled();
  });

  it('refuses a link with no BIE or no user', () => {
    const queries = [{targetLoginId: 'asker'}, {topLevelAsbiepId: '5'}, {topLevelAsbiepId: 'x', targetLoginId: 'asker'}];
    for (const query of queries) {
      const {component, service} = pageOf({query});

      component.ngOnInit();

      expect(component.problem).toBe('The link of this request is not valid.');
      component.accept();
      expect(service.transferOwnership).not.toHaveBeenCalled();
    }
  });

  it('says so when the BIE is unavailable or cannot be read', () => {
    const missing = pageOf({bie: null}).component;
    missing.ngOnInit();
    expect(missing.problem).toBe('The requested BIE is unavailable.');

    const forbidden = pageOf({lookupError: {status: 403}}).component;
    forbidden.ngOnInit();
    expect(forbidden.problem).toBe('You do not have access permission.');
    expect(forbidden.canAccept).toBe(false);
  });

  it('does not let a user who does not own the BIE accept, unless they are an administrator', () => {
    const other = pageOf({username: 'someone'});
    other.component.ngOnInit();
    expect(other.component.canTransfer).toBe(false);
    other.component.accept();
    expect(other.service.transferOwnership).not.toHaveBeenCalled();

    const admin = pageOf({username: 'someone', admin: true});
    admin.component.ngOnInit();
    expect(admin.component.canAccept).toBe(true);
  });

  it('compares the login ids of the owner and of the user without regard to case', () => {
    const {component} = pageOf({username: 'OWNER', bie: {owner: {loginId: 'owner'} as any}});

    component.ngOnInit();

    expect(component.canTransfer).toBe(true);
  });

  it('can be tried again when the transfer fails', () => {
    const {component, service, router} = pageOf();
    component.ngOnInit();
    service.transferOwnership.mockReturnValue(throwError(() => ({status: 500})) as any);

    component.accept();

    expect(component.busy).toBe(false);
    expect(router.navigateByUrl).not.toHaveBeenCalled();
  });

  it('says that the BIE is transferred, and why the notification was not sent, when only the e-mail failed', () => {
    const {component, service, router, snackBar} = pageOf();
    component.ngOnInit();
    service.transferOwnership.mockReturnValue(of({notificationWarning: 'No e-mail address.'}) as any);

    component.accept();

    expect(snackBar.open).toHaveBeenCalledWith(
      'Transferred, but the notification e-mail was not sent: No e-mail address.', '', {duration: 8000});
    expect(router.navigateByUrl).toHaveBeenCalledWith('/profile_bie');
  });

  it('says only \'Transferred\' when the notification was sent', () => {
    const {component, snackBar} = pageOf();
    component.ngOnInit();

    component.accept();

    expect(snackBar.open).toHaveBeenCalledWith('Transferred', '', {duration: 3000});
  });
});
