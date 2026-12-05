import { BieListComponent } from './bie-list.component';

describe('BieListComponent', () => {
  it('should be defined', () => {
    expect(BieListComponent).toBeTruthy();
  });

  describe('isOwnershipTransferRequestable', () => {
    function listFor(username: string, roles: string[] = ['end-user'], tenantEnabled = false) {
      const component = Object.create(BieListComponent.prototype) as any;
      Object.assign(component, { auth: { getUserToken: () => ({ username, roles, tenant: { enabled: tenantEnabled } }) } });
      return component;
    }

    it('is not offered for your own BIE in any state', () => {
      for (const state of ['WIP', 'QA', 'Production']) {
        expect(listFor('alice').isOwnershipTransferRequestable({ owner: { loginId: 'alice' }, state })).toBe(false);
      }
    });

    it('is offered for a BIE that someone else owns while it is in the WIP state', () => {
      expect(listFor('alice').isOwnershipTransferRequestable({ owner: { loginId: 'bob' }, state: 'WIP' })).toBe(true);
    });

    it('is offered for a BIE of the same kind of user as the requester: a developer\'s to a developer, an end-user\'s to an end-user', () => {
      const asDeveloper = listFor('alice', ['developer']);
      expect(asDeveloper.isOwnershipTransferRequestable({ owner: { loginId: 'bob', roles: ['developer'] }, state: 'WIP' })).toBe(true);
      expect(asDeveloper.isOwnershipTransferRequestable({ owner: { loginId: 'bob', roles: ['end_user'] }, state: 'WIP' })).toBe(false);
      const asEndUser = listFor('alice', ['end-user']);
      expect(asEndUser.isOwnershipTransferRequestable({ owner: { loginId: 'bob', roles: ['end_user'] }, state: 'WIP' })).toBe(true);
      expect(asEndUser.isOwnershipTransferRequestable({ owner: { loginId: 'bob', roles: ['developer'] }, state: 'WIP' })).toBe(false);
    });

    it('leaves the business contexts to the server when the tenants are enabled, as the dialog then offers the accounts of the tenants', () => {
      const list = listFor('alice', ['end-user'], true);

      expect(list.isOwnershipTransferRequestable({ owner: { loginId: 'bob', roles: ['developer'] }, state: 'WIP' })).toBe(true);
    });

    it('is not offered for a BIE that is not in the WIP state, as its owner cannot transfer it', () => {
      for (const state of ['QA', 'Production', 'Initiated', 'Discard', undefined]) {
        expect(listFor('alice').isOwnershipTransferRequestable({ owner: { loginId: 'bob' }, state })).toBe(false);
      }
    });
  });

  describe('requestOwnershipTransfer', () => {
    function listOf(request: ReturnType<typeof vi.fn>) {
      const component = Object.create(BieListComponent.prototype) as any;
      Object.assign(component, {
        mailService: { requestBieOwnershipTransfer: request },
        snackBar: { open: vi.fn() },
        busy: { set: vi.fn() },
      });
      return component;
    }

    it('names only the BIE, and leaves the recipient, the links and the names to the server', () => {
      const request = vi.fn(() => ({ subscribe: vi.fn() }));

      listOf(request).requestOwnershipTransfer({ topLevelAsbiepId: 7, den: 'Order. Details' });

      expect(request).toHaveBeenCalledTimes(1);
      expect(request).toHaveBeenCalledWith(7);
    });
  });
});
