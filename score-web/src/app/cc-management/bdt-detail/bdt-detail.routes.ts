import { Routes } from '@angular/router';

import { AuthService } from '../../authentication/auth.service';

export const BDT_DETAIL_ROUTES: Routes = [
  {
    path: 'data_type/:manifestId',
    children: [
      {
        path: 'accept-ownership-transfer-request',
        loadComponent: () => import('../cc-accept-ownership-transfer-request/cc-accept-ownership-transfer-request.component').then(m => m.CcAcceptOwnershipTransferRequestComponent),
        canActivate: [AuthService],
        data: { ccType: 'DT' },
        title: 'Core Component'
      },
      {
        path: '**',
        loadComponent: () => import('./bdt-detail.component').then(m => m.BdtDetailComponent),
        canActivate: [AuthService],
        title: 'Data Type'
      }
    ]
  }
];
