import { canReceiveOwnership, hasRoleOf, transferDialogRoles } from './ownership-transfer';

const developer = { roles: ['developer'] };
const endUser = { roles: ['end-user'] };
const endUserOfTheServer = { roles: ['end_user'] };
const administratorDeveloper = { roles: ['developer', 'admin'] };
const administratorEndUser = { roles: ['end-user', 'admin'] };

describe('ownership transfer rule', () => {
  describe('the roles of the Transfer Ownership dialog', () => {
    it('are the roles of the owner for a core component and a data type', () => {
      expect(transferDialogRoles('roles-of-owner', developer)).toEqual(['developer']);
      expect(transferDialogRoles('roles-of-owner', endUser)).toEqual(['end-user']);
      expect(transferDialogRoles('roles-of-owner', administratorDeveloper)).toEqual(['developer', 'admin']);
    });

    it('name the end-user role as the account list does, whichever way the owner has it', () => {
      expect(transferDialogRoles('roles-of-owner', endUserOfTheServer)).toEqual(['end-user']);
    });

    it('leave out what the account list does not know, as the token of a user may have more', () => {
      expect(transferDialogRoles('roles-of-owner', { roles: ['pending', 'developer', 'something'] })).toEqual(['developer']);
      expect(transferDialogRoles('roles-of-owner', undefined)).toEqual([]);
    });

    it('are the kind of the owner for a BIE and a BIE Package: developer, or else end-user', () => {
      expect(transferDialogRoles('kind-of-owner', developer)).toEqual(['developer']);
      expect(transferDialogRoles('kind-of-owner', endUser)).toEqual(['end-user']);
      expect(transferDialogRoles('kind-of-owner', administratorEndUser)).toEqual(['end-user']);
      expect(transferDialogRoles('kind-of-owner', administratorDeveloper)).toEqual(['developer']);
      expect(transferDialogRoles('kind-of-owner', { roles: [] })).toEqual(['end-user']);
    });
  });

  describe('the accounts that the list has for the roles', () => {
    it('are the developers for the role developer, and every account that is not a developer for end-user', () => {
      expect(hasRoleOf(['developer'], developer)).toBe(true);
      expect(hasRoleOf(['developer'], endUser)).toBe(false);
      expect(hasRoleOf(['end-user'], endUser)).toBe(true);
      expect(hasRoleOf(['end-user'], developer)).toBe(false);
      expect(hasRoleOf(['end-user'], administratorEndUser)).toBe(true);
      expect(hasRoleOf(['end-user'], administratorDeveloper)).toBe(false);
    });

    it('are the administrators too for the role admin, and any of the roles is enough', () => {
      expect(hasRoleOf(['developer', 'admin'], administratorEndUser)).toBe(true);
      expect(hasRoleOf(['developer', 'admin'], endUser)).toBe(false);
      expect(hasRoleOf(['end-user', 'admin'], developer)).toBe(false);
      expect(hasRoleOf(['end-user', 'admin'], administratorDeveloper)).toBe(true);
    });

    it('are everybody when there is no role to filter by, or none that the list knows', () => {
      expect(hasRoleOf([], endUser)).toBe(true);
      expect(hasRoleOf(['pending'], developer)).toBe(true);
    });
  });

  describe('who can ask for an item', () => {
    it('is a developer for the item of a developer, and an end-user for the item of an end-user', () => {
      for (const rule of ['roles-of-owner', 'kind-of-owner'] as const) {
        expect(canReceiveOwnership(rule, developer, developer)).toBe(true);
        expect(canReceiveOwnership(rule, developer, endUser)).toBe(false);
        expect(canReceiveOwnership(rule, endUser, endUser)).toBe(true);
        expect(canReceiveOwnership(rule, endUser, developer)).toBe(false);
      }
    });

    it('differs for an owner who is an administrator only where the dialogs differ', () => {
      // a core component of a developer who is an administrator goes to the administrators too
      expect(canReceiveOwnership('roles-of-owner', administratorDeveloper, administratorEndUser)).toBe(true);
      // a BIE of the same owner goes to developers only
      expect(canReceiveOwnership('kind-of-owner', administratorDeveloper, administratorEndUser)).toBe(false);
    });

    it('is anybody when the owner has no known role, as the dialog then has no role to filter by', () => {
      expect(canReceiveOwnership('roles-of-owner', { roles: [] }, developer)).toBe(true);
    });
  });
});
