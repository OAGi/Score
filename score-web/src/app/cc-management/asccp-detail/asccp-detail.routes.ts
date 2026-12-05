import { Routes } from '@angular/router';

import { AuthService } from '../../authentication/auth.service';

export const ASCCP_DETAIL_ROUTES: Routes = [
  {
    path: 'core_component/asccp/:manifestId',
    children: [
      {
        path: 'accept-ownership-transfer-request',
        loadComponent: () => import('../cc-accept-ownership-transfer-request/cc-accept-ownership-transfer-request.component').then(m => m.CcAcceptOwnershipTransferRequestComponent),
        canActivate: [AuthService],
        data: { ccType: 'ASCCP' },
        title: 'Core Component'
      },
      {
        path: 'plantuml',
        loadComponent: () => import('../cc-plantuml-diagram/cc-plantuml-diagram.component').then(m => m.CcPlantumlDiagramComponent),
        canActivate: [AuthService],
        title: 'Core Component Diagram'
      },
      {
        path: '**',
        loadComponent: () => import('./asccp-detail.component').then(m => m.AsccpDetailComponent),
        canActivate: [AuthService],
        title: 'Core Component'
      }
    ]
  }
];
