import { ROLE } from '../authentication/domain/role';

/** What the rule needs to know of a user: the roles, as the token of the user or the owner of an item has them. */
export interface RoleHolder {
  roles?: string[];
}

/**
 * Who the Transfer Ownership dialog offers as the new owner. The dialog lists the accounts that have one of the roles it is opened
 * with, so a developer's items go to developers and an end-user's to end-users (an administrator's account is offered to whoever the
 * dialog is opened with the role 'admin'). The dialog of a core component and of a data type is opened with the roles of its owner;
 * the dialog of a BIE and of a BIE Package, with the kind of its owner, developer or end-user.
 *
 * The same rule decides who can ask for an item, so that nobody is offered a request that the owner could not accept in the dialog:
 * the dialogs take their roles from here, and so does the request of a list. The rule is the dialog's, which is in the web
 * application: the server does not check who an item is transferred to, so it does not check who asks for it either.
 */
export type OwnershipTransferRule = 'roles-of-owner' | 'kind-of-owner';

const KNOWN_ROLES: string[] = [ROLE.DEVELOPER, ROLE.END_USER, ROLE.ADMIN];

/** The roles of the user that the account list knows. The server names the end-user role with an underscore (`end_user`). */
function knownRolesOf(user: RoleHolder | undefined): string[] {
  const roles = (user?.roles ?? []).map(role => role === 'end_user' ? ROLE.END_USER : role);
  return KNOWN_ROLES.filter(role => roles.includes(role));
}

function isDeveloper(user: RoleHolder | undefined): boolean {
  return (user?.roles ?? []).includes(ROLE.DEVELOPER);
}

/** The roles that the Transfer Ownership dialog is opened with, for an item of the owner. */
export function transferDialogRoles(rule: OwnershipTransferRule, owner: RoleHolder | undefined): string[] {
  return rule === 'kind-of-owner'
    ? [isDeveloper(owner) ? ROLE.DEVELOPER : ROLE.END_USER]
    : knownRolesOf(owner);
}

/**
 * Whether the account list, filtered by the roles, has the user: a developer for the role 'developer', anybody else for 'end-user', an
 * administrator for 'admin'. Without a role it has everybody.
 */
export function hasRoleOf(dialogRoles: string[], user: RoleHolder | undefined): boolean {
  const known = dialogRoles.filter(role => KNOWN_ROLES.includes(role));
  if (known.length === 0) {
    return true;
  }
  return known.some(role => {
    switch (role) {
      case ROLE.DEVELOPER:
        return isDeveloper(user);
      case ROLE.END_USER:
        return !isDeveloper(user);
      default:
        return (user?.roles ?? []).includes(ROLE.ADMIN);
    }
  });
}

/** Whether the owner could transfer an item to the user in the Transfer Ownership dialog: whether the user can ask for it. */
export function canReceiveOwnership(rule: OwnershipTransferRule, owner: RoleHolder | undefined, user: RoleHolder | undefined): boolean {
  return hasRoleOf(transferDialogRoles(rule, owner), user);
}
