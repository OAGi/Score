import { SelectionModel } from '@angular/cdk/collections';
import { of, Subject } from 'rxjs';
import { ModuleSetReleaseAssignComponent } from './module-set-release-assign.component';

describe('ModuleSetReleaseAssignComponent', () => {
  it('should be defined', () => {
    expect(ModuleSetReleaseAssignComponent).toBeTruthy();
  });

  describe('hrefLink', () => {
    const hrefLink = (type: string, manifestId: string): string[] =>
      ModuleSetReleaseAssignComponent.prototype.hrefLink.call({}, { type, manifestId } as any);

    it('links a Data Type to the Data Type page', () => {
      expect(hrefLink('DT', '7')).toEqual(['/data_type', '7']);
    });

    it('keeps the routes of the core component types', () => {
      expect(hrefLink('ACC', '7')).toEqual(['/core_component', 'acc', '7']);
      expect(hrefLink('ASCCP', '7')).toEqual(['/core_component', 'asccp', '7']);
    });
  });

  describe('selection of the assigned rows', () => {
    const rowA = { type: 'ACC', manifestId: '1' } as any;
    const rowB = { type: 'ASCCP', manifestId: '2' } as any;

    it('is cleared when another module is selected', () => {
      const tile = { elements: [], current: undefined } as any;
      const component: any = {
        tiles: [tile],
        rightSelection: new SelectionModel<any>(true, [rowA]),
        rightDataSource: { data: [rowA] },
        moduleSetRelease: { moduleSetReleaseId: 1 },
        moduleService: { getAssigned: () => of({}) },
        assignedMapToList: () => [rowB],
        filterRight: vi.fn(),
        isUpdating: false,
      };

      ModuleSetReleaseAssignComponent.prototype.onClickElement.call(component, tile, { moduleId: 9, directory: false } as any);

      expect(component.rightSelection.selected).toEqual([]);
      expect(component.rightDataSource.data).toEqual([rowB]);
      // The DEN search applies to the rows of this module, whose spelling may need another correction.
      expect(component.filterRight).toHaveBeenCalled();
    });

    it('is not unassigned when the row is not in the shown module', () => {
      const discardAssign = vi.fn();
      const component: any = {
        rightSelection: new SelectionModel<any>(true, [rowA]),
        rightDataSource: { data: [rowB], filteredData: [rowB] },
        shownSelection: ModuleSetReleaseAssignComponent.prototype['shownSelection'],
        moduleService: { discardAssign },
      };

      ModuleSetReleaseAssignComponent.prototype.unassign.call(component);

      expect(discardAssign).not.toHaveBeenCalled();
      expect(component.rightDataSource.data).toEqual([rowB]);
    });
  });

  describe('rows that a filter hides', () => {
    const shown = { type: 'ASCCP', manifestId: '2' } as any;
    const hidden = { type: 'ACC', manifestId: '1' } as any;
    const component = (service: any) => {
      const created = Object.create(ModuleSetReleaseAssignComponent.prototype) as any;
      created.leftSelection = new SelectionModel<any>(true, [hidden, shown]);
      created.rightSelection = new SelectionModel<any>(true, [hidden, shown]);
      created.leftDataSource = { data: [hidden, shown], filteredData: [shown] };
      created.rightDataSource = { data: [hidden, shown], filteredData: [shown] };
      created.selectedModuleElement = { moduleId: 9 };
      created.moduleSetRelease = { moduleSetReleaseId: 1 };
      created.moduleService = service;
      return created;
    };

    it('are neither assigned nor unassigned, although they are selected', () => {
      const createAssign = vi.fn(() => new Subject());
      const discardAssign = vi.fn(() => new Subject());
      const page = component({ createAssign, discardAssign });

      page.assign();
      page.unassign();

      expect(createAssign).toHaveBeenCalledWith(page.moduleSetRelease, 9, [shown]);
      expect(discardAssign).toHaveBeenCalledWith(page.moduleSetRelease, 9, [shown]);
    });

    it('do not count for the header checkbox', () => {
      const page = component({});
      const selection = new SelectionModel<any>(true, [hidden]);

      expect(page.isAllSelected(selection, page.leftDataSource)).toBe(false);
      selection.select(shown);
      expect(page.isAllSelected(selection, page.leftDataSource)).toBe(true);
    });
  });
});
