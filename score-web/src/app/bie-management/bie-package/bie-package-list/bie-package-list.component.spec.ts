import { BiePackageListComponent } from './bie-package-list.component';

describe('BiePackageListComponent', () => {
  it('should be defined', () => {
    expect(BiePackageListComponent).toBeTruthy();
  });
});


describe('BiePackageListComponent ownership transfer request', () => {
  function listFor(username: string, enabled = true) {
    const component = Object.create(BiePackageListComponent.prototype) as any;
    Object.assign(component, { auth: { getUserToken: () => ({ username, functionsRequiringEmailTransmission: { enabled } }) } });
    return component;
  }

  it('is offered for a BIE Package that someone else owns while it is in the WIP state', () => {
    expect(listFor('alice').isOwnershipTransferRequestable({ owner: { loginId: 'bob' }, state: 'WIP' })).toBe(true);
  });

  it('is not offered for a BIE Package that is not in the WIP state, as only such a BIE Package can be transferred', () => {
    for (const state of ['Draft', 'QA', 'Candidate', 'Production', 'Published', 'Deleted', undefined]) {
      expect(listFor('alice').isOwnershipTransferRequestable({ owner: { loginId: 'bob' }, state })).toBe(false);
    }
  });

  it('is not offered for a BIE Package of your own, or when Email-Based Workflows are off', () => {
    expect(listFor('alice').isOwnershipTransferRequestable({ owner: { loginId: 'alice' }, state: 'WIP' })).toBe(false);
    expect(listFor('alice', false).isOwnershipTransferRequestable({ owner: { loginId: 'bob' }, state: 'WIP' })).toBe(false);
  });
});

describe('BiePackageListComponent ownership transfer request and the Transfer Ownership dialog', () => {
  function listFor(username: string, roles: string[]) {
    const component = Object.create(BiePackageListComponent.prototype) as any;
    Object.assign(component, { auth: { getUserToken: () => ({ username, roles, functionsRequiringEmailTransmission: { enabled: true } }) } });
    return component;
  }

  it('is offered to a developer for a BIE Package of a developer, and to an end-user for a BIE Package of an end-user', () => {
    expect(listFor('alice', ['developer']).isOwnershipTransferRequestable(
      { owner: { loginId: 'bob', roles: ['developer'] }, state: 'WIP' })).toBe(true);
    expect(listFor('alice', ['end-user']).isOwnershipTransferRequestable(
      { owner: { loginId: 'bob', roles: ['end_user'] }, state: 'WIP' })).toBe(true);
  });

  it('is not offered across the kinds of users, as the dialog of the owner does not offer them', () => {
    expect(listFor('alice', ['end-user']).isOwnershipTransferRequestable(
      { owner: { loginId: 'bob', roles: ['developer'] }, state: 'WIP' })).toBe(false);
    expect(listFor('alice', ['developer']).isOwnershipTransferRequestable(
      { owner: { loginId: 'bob', roles: ['end_user'] }, state: 'WIP' })).toBe(false);
  });
});
