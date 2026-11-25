import {Routes} from '@angular/router';

import {AuthService} from '../../authentication/auth.service';

export const ASCCP_DETAIL_ROUTES: Routes = [
  {
    path: 'core_component/asccp/:manifestId',
    children: [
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
