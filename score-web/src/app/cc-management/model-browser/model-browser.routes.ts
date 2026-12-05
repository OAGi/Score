import { Routes } from '@angular/router';

import { AuthService } from '../../authentication/auth.service';

export const MODEL_BROWSER_ROUTES: Routes = [
  {
    path: 'core_component/browser/:type/:manifestId',
    children: [
      {
        path: 'plantuml',
        loadComponent: () => import('../cc-plantuml-diagram/cc-plantuml-diagram.component').then(m => m.CcPlantumlDiagramComponent),
        canActivate: [AuthService],
        title: 'Model Browser Diagram'
      },
      {
        path: '**',
        loadComponent: () => import('./model-browser.component').then(m => m.ModelBrowserComponent),
        canActivate: [AuthService],
        title: 'Model Browser'
      }
    ]
  }
];
