import { signal } from '@angular/core';
import { of, Subject } from 'rxjs';
import { DtListComponent } from './dt-list.component';

describe('DtListComponent', () => {
  it('should be defined', () => {
    expect(DtListComponent).toBeTruthy();
  });

  it('shows the spinner until the DT that was chosen in the dialog is created', () => {
    const created = new Subject<{ manifestId: number }>();
    const component = Object.create(DtListComponent.prototype) as any;
    component.busy = signal(false);
    component.libraryChoice = { library: { libraryId: 1 } };
    component.releaseChoice = { release: { releaseId: 2, workingRelease: true } };
    component.dialog = { open: () => ({ afterClosed: () => of({ manifestId: 3 }) }) };
    component.nodeService = { createDt: () => created };
    component.router = { navigateByUrl: vi.fn() };

    component.createDt();
    expect(component.busy()).toBe(true);

    created.next({ manifestId: 4 });
    created.complete();
    expect(component.busy()).toBe(false);
  });
});


describe('DtListComponent ownership transfer request', () => {
  function listFor(username: string, enabled = true) {
    const component = Object.create(DtListComponent.prototype) as any;
    Object.assign(component, { auth: { getUserToken: () => ({ username, functionsRequiringEmailTransmission: { enabled } }) } });
    return component;
  }

  it('is offered for a data type that someone else owns while it is in the WIP state', () => {
    expect(listFor('alice').isOwnershipTransferRequestable({ owner: { loginId: 'bob' }, state: 'WIP', type: 'DT' })).toBe(true);
  });

  it('is not offered for a data type that is not in the WIP state, as only such a data type can be transferred', () => {
    for (const state of ['Draft', 'QA', 'Candidate', 'Production', 'Published', 'Deleted', undefined]) {
      expect(listFor('alice').isOwnershipTransferRequestable({ owner: { loginId: 'bob' }, state, type: 'DT' })).toBe(false);
    }
  });

  it('is not offered for a data type of your own, or when Email-Based Workflows are off', () => {
    expect(listFor('alice').isOwnershipTransferRequestable({ owner: { loginId: 'alice' }, state: 'WIP', type: 'DT' })).toBe(false);
    expect(listFor('alice', false).isOwnershipTransferRequestable({ owner: { loginId: 'bob' }, state: 'WIP', type: 'DT' })).toBe(false);
  });
});

describe('DtListComponent ownership transfer request and the Transfer Ownership dialog', () => {
  function listFor(username: string, roles: string[]) {
    const component = Object.create(DtListComponent.prototype) as any;
    Object.assign(component, { auth: { getUserToken: () => ({ username, roles, functionsRequiringEmailTransmission: { enabled: true } }) } });
    return component;
  }

  it('is offered to a developer for a data type of a developer, and to an end-user for a data type of an end-user', () => {
    expect(listFor('alice', ['developer']).isOwnershipTransferRequestable(
      { owner: { loginId: 'bob', roles: ['developer'] }, state: 'WIP', type: 'DT' })).toBe(true);
    expect(listFor('alice', ['end-user']).isOwnershipTransferRequestable(
      { owner: { loginId: 'bob', roles: ['end_user'] }, state: 'WIP', type: 'DT' })).toBe(true);
  });

  it('is not offered across the kinds of users, as the dialog of the owner does not offer them', () => {
    expect(listFor('alice', ['end-user']).isOwnershipTransferRequestable(
      { owner: { loginId: 'bob', roles: ['developer'] }, state: 'WIP', type: 'DT' })).toBe(false);
    expect(listFor('alice', ['developer']).isOwnershipTransferRequestable(
      { owner: { loginId: 'bob', roles: ['end_user'] }, state: 'WIP', type: 'DT' })).toBe(false);
  });
});
