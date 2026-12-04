import { TestBed } from '@angular/core/testing';
import { runInInjectionContext, Type } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { SelectionModel } from '@angular/cdk/collections';
import { Observable, of, throwError } from 'rxjs';
import { BieUpliftProfileBieComponent } from '../../bie-management/bie-uplift/bie-uplift-profile-bie.component';
import { BieCopyProfileBieComponent } from '../../bie-management/bie-copy/bie-copy-profile-bie.component';
import { CodelistListDialogComponent } from '../../context-management/context-scheme/codelist-list-dialog/codelist-list-dialog.component';
import { BasedAccDialogComponent } from '../../cc-management/acc-detail/based-acc-dialog/based-acc-dialog.component';
import { AppendAssociationDialogComponent } from '../../cc-management/acc-detail/append-association-dialog/append-association-dialog.component';
import { CreateAsccpDialogComponent } from '../../cc-management/cc-list/create-asccp-dialog/create-asccp-dialog.component';
import { CreateBccpDialogComponent } from '../../cc-management/cc-list/create-bccp-dialog/create-bccp-dialog.component';
import { CreateVerbDialogComponent } from '../../cc-management/cc-list/create-verb-dialog/create-verb-dialog.component';
import { CreateBdtDialogComponent } from '../../cc-management/dt-list/create-bdt-dialog/create-bdt-dialog.component';
import { BieCreateAsccpComponent } from '../../bie-management/bie-create/bie-create-asccp.component';
import { CodeListUpliftComponent } from '../../code-list-management/code-list-uplift/code-list-uplift.component';
import { OasDocConfirmMessageDialogComponent } from '../../bie-management/openapi-doc/oas-doc-confirm-message-dialog/oas-doc-confirm-message-dialog.component';
import { BiePackageBieDialogComponent } from '../../bie-management/bie-package/bie-package-add-bie-dialog/bie-package-bie-dialog.component';
import { AssignBusinessTermBieComponent } from '../../business-term-management/assign-business-term/assign-business-term-bie.component';
import { AssignBusinessTermBtComponent } from '../../business-term-management/assign-business-term/assign-business-term-bt.component';
import { AssignedBusinessTermListComponent } from '../../business-term-management/assigned-business-term-list/assigned-business-term-list.component';
import { OasDocAssignDialogComponent } from '../../bie-management/openapi-doc/oas-doc-assign-dialog/oas-doc-assign-dialog.component';
import { TransferOwnershipDialogComponent } from '../transfer-ownership-dialog/transfer-ownership-dialog.component';
import { TransferOwnershipListComponent } from '../../account-management/take-ownership-list/transfer-ownership-list.component';

/** Stands in for whatever a picker injects: every property and call gives another one. */
function anything(): any {
  return new Proxy(function () {}, {
    get: (_, property) => property === Symbol.toPrimitive ? () => '' : property === 'then' ? undefined : anything(),
    apply: () => anything()
  });
}

const createdComponents: { ngOnDestroy?: () => void }[] = [];

function destroyPickers(): void {
  while (createdComponents.length > 0) {
    createdComponents.pop()?.ngOnDestroy?.();
  }
  TestBed.resetTestingModule();
}

/** A picker whose list is answered by `answer`. */
function picker(type: Type<unknown>, service: string, answer: () => Observable<unknown>): any {
  const injector = {
    get: (token: unknown) => {
      try {
        return TestBed.inject(token as any, null) ?? anything();
      } catch {
        return anything();
      }
    }
  };
  const component = runInInjectionContext(injector as any, () => new type()) as any;
  createdComponents.push(component);
  component[service] = new Proxy({}, { get: () => () => answer() });
  return component;
}

/** A page of the list; its rows are new objects, as from the server. */
const page = (...list: object[]) => () => of({ list: list.map(row => ({ ...row })), length: list.length, page: 0, size: 10 });

describe('pickers of one row, when the list loads', () => {
  afterEach(() => destroyPickers());

  it.each<[string, Type<unknown>, string]>([
    ['BieUpliftProfileBieComponent', BieUpliftProfileBieComponent, 'bieListService'],
    ['BieCopyProfileBieComponent', BieCopyProfileBieComponent, 'bieListService'],
    ['CodelistListDialogComponent', CodelistListDialogComponent, 'service'],
    ['BasedAccDialogComponent', BasedAccDialogComponent, 'ccListService'],
    ['AppendAssociationDialogComponent', AppendAssociationDialogComponent, 'ccListService'],
    ['CreateAsccpDialogComponent', CreateAsccpDialogComponent, 'ccListService'],
    ['CreateBccpDialogComponent', CreateBccpDialogComponent, 'ccListService'],
    ['CreateVerbDialogComponent', CreateVerbDialogComponent, 'ccListService'],
    ['CreateBdtDialogComponent', CreateBdtDialogComponent, 'ccListService'],
    ['BieCreateAsccpComponent', BieCreateAsccpComponent, 'ccListService'],
    ['CodeListUpliftComponent', CodeListUpliftComponent, 'service'],
    ['AssignBusinessTermBtComponent', AssignBusinessTermBtComponent, 'businessTermService'],
    ['OasDocConfirmMessageDialogComponent', OasDocConfirmMessageDialogComponent, 'bieListService'],
    ['TransferOwnershipDialogComponent', TransferOwnershipDialogComponent, 'accountService'],
    ['TransferOwnershipListComponent', TransferOwnershipListComponent, 'service'],
  ])('%s clears the selection when a page arrives and when the load fails', (_, type, service) => {
    let answer: () => Observable<unknown> = page({ id: 1 });
    const component = picker(type, service, () => answer());
    const loadAfterSelecting = () => {
      component.selection.select({ id: 1 });
      component.load(new HttpParams()).subscribe({ error: () => {} });
    };

    loadAfterSelecting();
    expect(component.selection.selected).toEqual([]);

    answer = () => throwError(() => new Error('failed'));
    loadAfterSelecting();
    expect(component.selection.selected).toEqual([]);
  });

  it.each([
    ['clears the selection in Replace mode', false, 0],
    ['keeps the selection in Add mode', true, 1],
  ])('the BIE Package BIE dialog %s', (_, multiple, left) => {
    const component = picker(BiePackageBieDialogComponent, 'service', page({ topLevelAsbiepId: 1 }));
    component.selection = new SelectionModel<any>(multiple, [], true, (a, b) => a.topLevelAsbiepId === b.topLevelAsbiepId);
    component.selection.select({ topLevelAsbiepId: 1 });

    component.load(new HttpParams()).subscribe();

    expect(component.selection.selected).toHaveLength(left);
  });
});

describe('pickers of several rows, when the list loads', () => {
  afterEach(() => destroyPickers());

  it.each<[string, Type<unknown>, string, object]>([
    ['AssignBusinessTermBieComponent', AssignBusinessTermBieComponent, 'businessTermService', { type: 'ASBIE', bieId: 1 }],
    ['AssignedBusinessTermListComponent', AssignedBusinessTermListComponent, 'service', { bieType: 'ASBIE', assignedBizTermId: 1 }],
    ['OasDocAssignDialogComponent', OasDocAssignDialogComponent, 'openAPIService', { topLevelAsbiepId: 1 }],
  ])('%s keeps the row selected, once, also after another page', (_, type, service, row) => {
    let answer: () => Observable<unknown> = page(row);
    const component = picker(type, service, () => answer());
    component.selection.select({ ...row });

    answer = page();
    component.load(new HttpParams()).subscribe();
    answer = page(row);
    component.load(new HttpParams()).subscribe();
    component.selection.select({ ...row });

    expect(component.selection.isSelected({ ...row })).toBe(true);
    expect(component.selection.selected).toHaveLength(1);
  });

  it('tells an ASBIE and a BBIE assignment with the same ID apart', () => {
    const component = picker(AssignedBusinessTermListComponent, 'service', page());
    component.selection.select({ bieType: 'ASBIE', assignedBizTermId: 1 });

    expect(component.selection.isSelected({ bieType: 'BBIE', assignedBizTermId: 1 })).toBe(false);
  });

  it('keeps what was chosen for a selected BIE of an OpenAPI Document, also an Array Indicator changed after a reload', () => {
    const row = { topLevelAsbiepId: 1, verb: 'GET', messageBody: 'Response', lastUpdateTimestamp: 0, owner: 'o' };
    const component = picker(OasDocAssignDialogComponent, 'openAPIService', page(row));
    let shown: any;
    const load = () => component.load(new HttpParams()).subscribe((resp: any) => shown = resp.list[0]);
    load();
    component.selection.select(shown);
    component.verbSelection[1] = 'POST';
    component.messageBodySelection[1] = 'Request';

    load();
    shown.arrayIndicator = true;
    component.onArrayIndicatorChange(shown);

    expect([component.verbSelection[1], component.messageBodySelection[1]]).toEqual(['POST', 'Request']);
    expect(component.selection.selected[0].arrayIndicator).toBe(true);
  });
});
