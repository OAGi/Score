import { Routes } from '@angular/router';

import { AuthService } from '../../authentication/auth.service';

export const ACC_DETAIL_ROUTES: Routes = [
  {
    path: 'core_component/acc/:manifestId',
    children: [
      {
        path: 'accept-ownership-transfer-request',
        loadComponent: () => import('../cc-accept-ownership-transfer-request/cc-accept-ownership-transfer-request.component').then(m => m.CcAcceptOwnershipTransferRequestComponent),
        canActivate: [AuthService],
        data: { ccType: 'ACC' },
        title: 'Core Component'
      },
      {
        path: '**',
        loadComponent: () => import('./acc-detail.component').then(m => m.AccDetailComponent),
        canActivate: [AuthService],
        title: 'Core Component'
      }
    ]
  }
];
