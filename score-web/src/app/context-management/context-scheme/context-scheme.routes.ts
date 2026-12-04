import { Routes } from '@angular/router';

import { AuthService } from '../../authentication/auth.service';

import { ContextSchemeListComponent } from './context-scheme-list/context-scheme-list.component';
import { ContextSchemeCreateComponent } from './context-scheme-create/context-scheme-create.component';
import { ContextSchemeDetailComponent } from './context-scheme-detail/context-scheme-detail.component';

export const CONTEXT_SCHEME_ROUTES: Routes = [
  {
    path: 'context_management',
    children: [
      {
        path: 'context_scheme',
        component: ContextSchemeListComponent,
        canActivate: [AuthService],
        title: 'Context Scheme'
      },
      {
        path: 'context_scheme/create',
        component: ContextSchemeCreateComponent,
        canActivate: [AuthService],
        title: 'Create Context Scheme'
      },
      {
        path: 'context_scheme/:id',
        component: ContextSchemeDetailComponent,
        canActivate: [AuthService],
        title: 'Context Scheme'
      },
    ]
  }
];
