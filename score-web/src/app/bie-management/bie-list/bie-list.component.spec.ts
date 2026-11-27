import {BieListComponent} from './bie-list.component';

describe('BieListComponent', () => {
  it('should be defined', () => {
    expect(BieListComponent).toBeTruthy();
  });

  describe('isOwnershipTransferRequestable', () => {
    function listFor(username: string) {
      const component = Object.create(BieListComponent.prototype) as any;
      Object.assign(component, {auth: {getUserToken: () => ({username})}});
      return component;
    }

    it('is not offered for your own BIE in any state', () => {
      for (const state of ['WIP', 'QA', 'Production']) {
        expect(listFor('alice').isOwnershipTransferRequestable({owner: {loginId: 'alice'}, state})).toBe(false);
      }
    });

    it('is offered for a BIE that someone else owns', () => {
      expect(listFor('alice').isOwnershipTransferRequestable({owner: {loginId: 'bob'}, state: 'QA'})).toBe(true);
    });
  });

  describe('requestOwnershipTransfer', () => {
    function listOf(request: ReturnType<typeof vi.fn>) {
      const component = Object.create(BieListComponent.prototype) as any;
      Object.assign(component, {
        mailService: {requestBieOwnershipTransfer: request},
        snackBar: {open: vi.fn()},
        busy: {set: vi.fn()},
      });
      return component;
    }

    it('names only the BIE, and leaves the recipient, the links and the names to the server', () => {
      const request = vi.fn(() => ({subscribe: vi.fn()}));

      listOf(request).requestOwnershipTransfer({topLevelAsbiepId: 7, den: 'Order. Details'});

      expect(request).toHaveBeenCalledTimes(1);
      expect(request).toHaveBeenCalledWith(7);
    });
  });
});
