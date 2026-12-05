import { of, throwError } from 'rxjs';
import { AssignedBusinessTermDetailComponent } from './assigned-business-term-detail.component';

describe('AssignedBusinessTermDetailComponent', () => {
  it('should be defined', () => {
    expect(AssignedBusinessTermDetailComponent).toBeTruthy();
  });

  describe('preferred business term overwrite warning', () => {
    function setup(primaryList: { assignedBizTermId: number }[]) {
      const component = Object.create(AssignedBusinessTermDetailComponent.prototype) as any;
      component.service = { findIfPrimaryExist: vi.fn(() => of({ list: primaryList, length: primaryList.length })) };
      component.confirmDialogService = {
        newConfig: () => ({ data: {} }),
        open: vi.fn(() => ({ afterClosed: () => of(false) }))
      };
      component.doUpdate = vi.fn();
      return component;
    }

    const edited = { assignedBizTermId: 5, bieId: 1, bieType: 'ASBIE', primaryIndicator: true } as any;

    it('updates without a warning when the edited assignment is the only preferred one', () => {
      const component = setup([{ assignedBizTermId: 5 }]);
      component.checkIfPrimaryWillBeOverwrittenAndDoUpdate(edited);
      expect(component.confirmDialogService.open).not.toHaveBeenCalled();
      expect(component.doUpdate).toHaveBeenCalledWith(edited);
    });

    it('warns when another assignment of the node is preferred', () => {
      const component = setup([{ assignedBizTermId: 5 }, { assignedBizTermId: 6 }]);
      component.checkIfPrimaryWillBeOverwrittenAndDoUpdate(edited);
      expect(component.confirmDialogService.open).toHaveBeenCalled();
      expect(component.doUpdate).not.toHaveBeenCalled();
    });
  });
  describe('the optional Type Code', () => {
    function isDisabled(typeCode: any) {
      const component = Object.create(AssignedBusinessTermDetailComponent.prototype) as any;
      component.assignedBusinessTerm = { assignedBizTermId: 5, bieType: 'ASBIE', primaryIndicator: false, typeCode };
      return component.isDisabled();
    }

    it.each(['', null, undefined, 'code'])('does not hold back Update when it is %j', typeCode => {
      expect(isDisabled(typeCode)).toBe(false);
    });
  });

  describe('updating an assignment with an empty Type Code', () => {
    function setup(unique: boolean) {
      const component = Object.create(AssignedBusinessTermDetailComponent.prototype) as any;
      component.service = { checkAssignmentUniqueness: vi.fn(() => of(unique)) };
      component.confirmDialogService = {
        newConfig: () => ({ data: {} }),
        open: vi.fn(() => ({ afterClosed: () => of(false) }))
      };
      component.checkIfPrimaryWillBeOverwrittenAndDoUpdate = vi.fn();
      component.assignedBusinessTerm = {
        assignedBizTermId: 5, bieId: 1, bieType: 'ASBIE', businessTermId: 7,
        typeCode: '', primaryIndicator: false
      } as any;
      return component;
    }

    it('shows the duplicate dialog and does not update when another assignment has no Type Code', () => {
      const component = setup(false);
      component.update();
      expect(component.service.checkAssignmentUniqueness)
        .toHaveBeenCalledWith(1, 'ASBIE', 7, '', false, 5);
      expect(component.confirmDialogService.open).toHaveBeenCalled();
      expect(component.checkIfPrimaryWillBeOverwrittenAndDoUpdate).not.toHaveBeenCalled();
    });

    it('goes on to update when no other assignment has an empty Type Code', () => {
      const component = setup(true);
      component.update();
      expect(component.confirmDialogService.open).not.toHaveBeenCalled();
      expect(component.checkIfPrimaryWillBeOverwrittenAndDoUpdate)
        .toHaveBeenCalledWith(component.assignedBusinessTerm);
    });

    it('explains the duplicate in the dialog', () => {
      const component = setup(false);
      component.update();
      const config = component.confirmDialogService.open.mock.calls[0][0];
      expect(config.data.header).toBe('Invalid parameters');
      expect(config.data.content).toEqual([
        'Another business term assignment for the same BIE and type code already exists!'
      ]);
    });
  });

  describe('opening an assignment that cannot be loaded', () => {
    function open(query: any, result: any) {
      const component = Object.create(AssignedBusinessTermDetailComponent.prototype) as any;
      component.route = { snapshot: { queryParams: query } };
      component.service = { getAssignedBusinessTerm: vi.fn(() => result) };
      component.titleService = { setTitle: vi.fn() };
      component.snackBar = { open: vi.fn() };
      component.router = { navigateByUrl: vi.fn() };
      component.ngOnInit();
      return component;
    }

    const list = '/business_term_management/assign_business_term';

    it('goes back to the list when the link has no type and id', () => {
      const component = open({}, of(undefined));
      expect(component.service.getAssignedBusinessTerm).not.toHaveBeenCalled();
      expect(component.snackBar.open).toHaveBeenCalledWith(
        'The requested business term assignment is unavailable.', '', { duration: 3000 });
      expect(component.router.navigateByUrl).toHaveBeenCalledWith(list);
    });

    it.each([404, 400])('says the assignment is unavailable for %i', status => {
      const component = open({ type: 'ASBIE', id: '5' }, throwError(() => ({ status })));
      expect(component.snackBar.open).toHaveBeenCalledWith(
        'The requested business term assignment is unavailable.', '', { duration: 3000 });
      expect(component.router.navigateByUrl).toHaveBeenCalledWith(list);
    });

    it('says there is no access permission for 403', () => {
      const component = open({ type: 'ASBIE', id: '5' }, throwError(() => ({ status: 403 })));
      expect(component.snackBar.open).toHaveBeenCalledWith('You do not have access permission.', '', { duration: 3000 });
      expect(component.router.navigateByUrl).toHaveBeenCalledWith(list);
    });
  });
});
