import { Routes } from '@angular/router';

import { AuthService } from '../../authentication/auth.service';

export const BCCP_DETAIL_ROUTES: Routes = [
  {
    path: 'core_component/bccp/:manifestId',
    children: [
      {
        path: 'accept-ownership-transfer-request',
        loadComponent: () => import('../cc-accept-ownership-transfer-request/cc-accept-ownership-transfer-request.component').then(m => m.CcAcceptOwnershipTransferRequestComponent),
        canActivate: [AuthService],
        data: { ccType: 'BCCP' },
        title: 'Core Component'
      },
      {
        path: '**',
        loadComponent: () => import('./bccp-detail.component').then(m => m.BccpDetailComponent),
        canActivate: [AuthService],
        title: 'Core Component'
      }
    ]
  }
];
