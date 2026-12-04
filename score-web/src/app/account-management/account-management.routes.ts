import { PendingDetailComponent } from './pending-detail/pending-detail.component';
import { PendingListComponent } from './pending-list/pending-list.component';
import { allOf, canActivateUser, MULTI_TENANT_ON, ONLY_ADMINISTRATORS } from '../authentication/can-activate-user';
import { Routes } from '@angular/router';

import { AccountListComponent } from './account-list/account-list.component';
import { AccountDetailComponent } from './account-detail/account-detail.component';
import { AccountCreateComponent } from './account-create/account-create.component';
import { TenantListComponent } from './tenant-list/tenant-list.component';
import { TenantBusinessCtxDetailComponent } from './tenant-biz-ctx-detail/tenant-biz-ctx-detail.component';
import { TenantUserDetailComponent } from './tenant-user-detail/tenant-user-detail.component';
import { TenantCreateComponent } from './tenant-create/tenant-create.component';
import { UpdateTenantComponent } from './tenant-update/tenant-update.component';
import { TransferOwnershipListComponent } from './take-ownership-list/transfer-ownership-list.component';

const administrator = canActivateUser(ONLY_ADMINISTRATORS);
const tenantAdministrator = canActivateUser(allOf(ONLY_ADMINISTRATORS, MULTI_TENANT_ON));

export const ACCOUNT_MANAGEMENT_ROUTES: Routes = [
  {
    path: 'account',
    component: AccountListComponent,
    canActivate: [administrator],
    title: 'Account'
  },
  {
    path: 'account/create',
    component: AccountCreateComponent,
    canActivate: [administrator],
    title: 'Create Account'
  },
  {
    path: 'account/transfer_ownership',
    component: TransferOwnershipListComponent,
    canActivate: [administrator],
    title: 'Transfer Ownership'
  },
  {
    path: 'account/pending',
    component: PendingListComponent,
    canActivate: [administrator],
    title: 'Pending Account'
  },
  {
    path: 'account/pending/:id',
    component: PendingDetailComponent,
    canActivate: [administrator],
    title: 'Pending Account'
  },
  {
    path: 'account/:id',
    component: AccountDetailComponent,
    canActivate: [administrator],
    title: 'Account'
  },
  {
    path: 'tenant',
    component: TenantListComponent,
    canActivate: [tenantAdministrator],
    title: 'Tenant'
  },
  {
    path: 'tenant/create',
    component: TenantCreateComponent,
    canActivate: [tenantAdministrator],
    title: 'Create Tenant'
  },
  {
    path: 'tenant/:id',
    component: UpdateTenantComponent,
    canActivate: [tenantAdministrator],
    title: 'Tenant'
  },
  {
    path: 'tenant/bis-ctx/:id',
    component: TenantBusinessCtxDetailComponent,
    canActivate: [tenantAdministrator],
    title: 'Tenant Business Context'
  },
  {
    path: 'tenant/users/:id',
    component: TenantUserDetailComponent,
    canActivate: [tenantAdministrator],
    title: 'Tenant Users'
  },
];
