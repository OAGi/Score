import { Routes } from '@angular/router';
import { BUSINESS_CONTEXT_ROUTES } from './business-context/business-context.routes';
import { CONTEXT_CATEGORY_ROUTES } from './context-category/context-category.routes';
import { CONTEXT_SCHEME_ROUTES } from './context-scheme/context-scheme.routes';

export const CONTEXT_MANAGEMENT_ROUTES: Routes = [...CONTEXT_CATEGORY_ROUTES, ...CONTEXT_SCHEME_ROUTES, ...BUSINESS_CONTEXT_ROUTES];
