import { of } from 'rxjs';
import { AccDetailComponent } from './acc-detail.component';

describe('AccDetailComponent saving with Validation Results open', () => {
  it('marks the results as outdated after a save that keeps the tree', () => {
    const component = Object.create(AccDetailComponent.prototype) as any;
    component.service = { updateNodes: () => of({}) };
    component.entityTypeChanged = new Map();
    component.dataSource = { resetChanged: vi.fn() };
    component.validation = { markStale: vi.fn() };
    component.snackBar = { open: vi.fn() };
    Object.defineProperty(component, 'selectedNode', { value: undefined });

    component._updateNodes([]);

    expect(component.validation.markStale).toHaveBeenCalled();
  });
});
