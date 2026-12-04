import { Routes } from '@angular/router';

import { ContextCategoryListComponent } from './context-category-list/context-category-list.component';
import { ContextCategoryCreateComponent } from './context-category-create/context-category-create.component';
import { ContextCategoryDetailComponent } from './context-category-detail/context-category-detail.component';
import { AuthService } from '../../authentication/auth.service';

export const CONTEXT_CATEGORY_ROUTES: Routes = [
  {
    path: 'context_management',
    children: [
      {
        path: 'context_category',
        component: ContextCategoryListComponent,
        canActivate: [AuthService],
        title: 'Context Category'
      },
      {
        path: 'context_category/create',
        component: ContextCategoryCreateComponent,
        canActivate: [AuthService],
        title: 'Create Context Category'
      },
      {
        path: 'context_category/:id',
        component: ContextCategoryDetailComponent,
        canActivate: [AuthService],
        title: 'Context Category'
      }
    ]
  }
];
