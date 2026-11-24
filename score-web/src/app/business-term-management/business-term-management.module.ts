import {NgModule} from '@angular/core';
import {CommonModule} from '@angular/common';
import {RouterModule, Routes} from '@angular/router';
import {FormsModule, ReactiveFormsModule} from '@angular/forms';
import {ScoreCommonModule} from '../common/score-common.module';
import {MaterialModule} from '../material.module';
import {AuthService} from '../authentication/auth.service';
import {BUSINESS_TERM_USERS, canActivateUser} from '../authentication/can-activate-user';
import {BusinessTermService} from './domain/business-term.service';
import {BusinessTermListComponent} from './business-term-list/business-term-list.component';
import {BusinessTermCreateComponent} from './business-term-create/business-term-create.component';
import {ConfirmDialogModule} from '../common/confirm-dialog/confirm-dialog.module';
import {BusinessTermDetailComponent} from './business-term-detail/business-term-detail.component';
import {AssignedBusinessTermListComponent} from './assigned-business-term-list/assigned-business-term-list.component';
import {AssignBusinessTermBtComponent} from './assign-business-term/assign-business-term-bt.component';
import {AssignBusinessTermBieComponent} from './assign-business-term/assign-business-term-bie.component';
import {AssignedBusinessTermDetailComponent} from './assigned-business-term-detail/assigned-business-term-detail.component';
import {BusinessTermImportDialogComponent} from './business-term-import-dialog/business-term-import-dialog.component';
import {BusinessTermWhereUsedDialogComponent} from './business-term-where-used-dialog/business-term-where-used-dialog.component';
import {BusinessTermUsageTreeComponent} from './business-term-usage-tree/business-term-usage-tree.component';
import {BranchSelectorComponent} from '../common/branch-selector/branch-selector.component';
import {BusinessContextSelectorComponent} from '../common/business-context-selector/business-context-selector.component';
import {TreeViewportComponent} from '../common/tree-viewport/tree-viewport.component';
import {TreeNodeDecorationsComponent} from '../common/tree-viewport/tree-node-decorations.component';
import {BieEditService} from '../bie-management/bie-edit/domain/bie-edit.service';
import {CcNodeService} from '../cc-management/domain/core-component-node.service';
import {TranslatePipe} from '@ngx-translate/core';
import {SearchBarModule} from '../common/search-bar/search-bar.module';
import {ColumnSelectorModule} from '../common/column-selector/column-selector.module';
import {TitleWithLibrarySelector} from '../common/title-with-library-selector/title-with-library-selector';
import {BieCompactRowComponent} from '../bie-management/bie-compact-row/bie-compact-row.component';
import {SCORE_TABLE} from '../common/score-table';
import {RecordCompactRowComponent} from '../common/record-compact-row';
import {ResponsiveButtonComponent} from '../common/responsive-button';

const businessTermUser = canActivateUser(BUSINESS_TERM_USERS);

const routes: Routes = [
  {
    path: 'business_term_management',
    children: [
      {
        path: 'business_term',
        component: BusinessTermListComponent,
        canActivate: [AuthService, businessTermUser],
        title: 'Business Term'
      },
      {
        path: 'business_term/create',
        component: BusinessTermCreateComponent,
        canActivate: [AuthService, businessTermUser],
        title: 'Create Business Term'
      },
      {
        path: 'business_term/:id',
        component: BusinessTermDetailComponent,
        canActivate: [AuthService, businessTermUser],
        title: 'Business Term'
      },
      {
        path: 'assign_business_term',
        children: [
          {
            path: '',
            component: AssignedBusinessTermListComponent,
            canActivate: [AuthService, businessTermUser],
            title: 'Assign Business Term'
          },
          {
            path: 'details/:id',
            component: AssignedBusinessTermDetailComponent,
            canActivate: [AuthService, businessTermUser],
            title: 'Assign Business Term'
          },
          {
            path: 'create',
            children: [
              {
                path: '',
                component: AssignBusinessTermBieComponent,
                canActivate: [AuthService, businessTermUser],
                title: 'Assign Business Term'
              },
              {
                path: 'bt',
                component: AssignBusinessTermBtComponent,
                canActivate: [AuthService, businessTermUser],
                title: 'Assign Business Term'
              }
            ]
          }
        ]
      }
    ]
  }
];

@NgModule({
    imports: [
        RouterModule.forChild(routes),
        FormsModule,
        ReactiveFormsModule,
        MaterialModule,
        ConfirmDialogModule,
        CommonModule,
        ScoreCommonModule,
        TranslatePipe,
        SearchBarModule,
        ColumnSelectorModule,
        TitleWithLibrarySelector,
        BieCompactRowComponent,
        RecordCompactRowComponent,
        ResponsiveButtonComponent,
        TreeViewportComponent,
        TreeNodeDecorationsComponent,
        BusinessTermUsageTreeComponent,
        BusinessContextSelectorComponent,
        BranchSelectorComponent,
        ...SCORE_TABLE
    ],
  declarations: [
    BusinessTermListComponent,
    BusinessTermCreateComponent,
    BusinessTermDetailComponent,
    BusinessTermImportDialogComponent,
    BusinessTermWhereUsedDialogComponent,
    AssignedBusinessTermListComponent,
    AssignBusinessTermBtComponent,
    AssignBusinessTermBieComponent,
    AssignedBusinessTermDetailComponent
  ],
  providers: [
    BusinessTermService,
    BieEditService,
    CcNodeService
  ]
})
export class BusinessTermManagementModule {
}
