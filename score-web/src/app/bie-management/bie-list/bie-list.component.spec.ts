import {BieListComponent} from './bie-list.component';

describe('BieListComponent', () => {
  it('should be defined', () => {
    expect(BieListComponent).toBeTruthy();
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
