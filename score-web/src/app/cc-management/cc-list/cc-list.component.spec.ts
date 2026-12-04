import { CcListComponent } from './cc-list.component';

describe('CcListComponent', () => {
  it('should be defined', () => {
    expect(CcListComponent).toBeTruthy();
  });
});


describe('CcListComponent ownership transfer request', () => {
  function listFor(username: string, enabled = true) {
    const component = Object.create(CcListComponent.prototype) as any;
    Object.assign(component, { auth: { getUserToken: () => ({ username, functionsRequiringEmailTransmission: { enabled } }) } });
    return component;
  }

  it('is offered for a core component that someone else owns while it is in the WIP state', () => {
    expect(listFor('alice').isOwnershipTransferRequestable({ owner: { loginId: 'bob' }, state: 'WIP', type: 'ACC' })).toBe(true);
  });

  it('is not offered for a core component that is not in the WIP state, as only such a core component can be transferred', () => {
    for (const state of ['Draft', 'QA', 'Candidate', 'Production', 'Published', 'Deleted', undefined]) {
      expect(listFor('alice').isOwnershipTransferRequestable({ owner: { loginId: 'bob' }, state, type: 'ACC' })).toBe(false);
    }
  });

  it('is not offered for a core component of your own, or when Email-Based Workflows are off', () => {
    expect(listFor('alice').isOwnershipTransferRequestable({ owner: { loginId: 'alice' }, state: 'WIP', type: 'ACC' })).toBe(false);
    expect(listFor('alice', false).isOwnershipTransferRequestable({ owner: { loginId: 'bob' }, state: 'WIP', type: 'ACC' })).toBe(false);
  });
});

describe('CcListComponent ownership transfer request for an association', () => {
  it('is not offered for an ASCC or a BCC, which have no owner of their own', () => {
    const component = Object.create(CcListComponent.prototype) as any;
    Object.assign(component, { auth: { getUserToken: () => ({ username: 'alice', functionsRequiringEmailTransmission: { enabled: true } }) } });

    for (const type of ['ASCC', 'BCC']) {
      expect(component.isOwnershipTransferRequestable({ owner: { loginId: 'bob' }, state: 'WIP', type })).toBe(false);
    }
  });
});

describe('CcListComponent ownership transfer request and the Transfer Ownership dialog', () => {
  function listFor(username: string, roles: string[]) {
    const component = Object.create(CcListComponent.prototype) as any;
    Object.assign(component, { auth: { getUserToken: () => ({ username, roles, functionsRequiringEmailTransmission: { enabled: true } }) } });
    return component;
  }

  it('is offered to a developer for a core component of a developer, and to an end-user for a core component of an end-user', () => {
    expect(listFor('alice', ['developer']).isOwnershipTransferRequestable(
      { owner: { loginId: 'bob', roles: ['developer'] }, state: 'WIP', type: 'ACC' })).toBe(true);
    expect(listFor('alice', ['end-user']).isOwnershipTransferRequestable(
      { owner: { loginId: 'bob', roles: ['end_user'] }, state: 'WIP', type: 'ACC' })).toBe(true);
  });

  it('is not offered across the kinds of users, as the dialog of the owner does not offer them', () => {
    expect(listFor('alice', ['end-user']).isOwnershipTransferRequestable(
      { owner: { loginId: 'bob', roles: ['developer'] }, state: 'WIP', type: 'ACC' })).toBe(false);
    expect(listFor('alice', ['developer']).isOwnershipTransferRequestable(
      { owner: { loginId: 'bob', roles: ['end_user'] }, state: 'WIP', type: 'ACC' })).toBe(false);
  });
});
