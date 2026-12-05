import { CcFlatNode } from '../domain/cc-flat-tree';
import { CcGraph } from '../domain/core-component-node';
import { FindUsagesCcFlatNodeDatabase, FindUsagesDialogComponent } from './find-usages-dialog.component';

function graphWithUserExtensionAssociationWithoutTargetAcc(): CcGraph {
  return {
    graph: {
      nodes: {
        'ACC-1': {
          type: 'ACC', manifestId: 1, objectClassTerm: 'Extension', deprecated: false, state: 'Published'
        },
        'ASCCP-3': {
          type: 'ASCCP', manifestId: 3, propertyTerm: 'Enterprise Unit User Extension Group', deprecated: false, state: 'Published'
        }
      },
      edges: {
        'ACC-1': { targets: ['ASCCP-3'] }
      }
    }
  };
}

function graphWithUserExtensionAssociationWithTargetAcc(): CcGraph {
  const graph = graphWithUserExtensionAssociationWithoutTargetAcc();
  graph.graph.nodes['ACC-4'] = {
    type: 'ACC', manifestId: 4, objectClassTerm: 'Enterprise Unit User Extension Group', deprecated: false, state: 'Published'
  };
  graph.graph.nodes['ASCCP-5'] = {
    type: 'ASCCP', manifestId: 5, propertyTerm: 'Product Classification', deprecated: false, state: 'Published'
  };
  graph.graph.edges['ASCCP-3'] = { targets: ['ACC-4'] };
  graph.graph.edges['ACC-4'] = { targets: ['ASCCP-5'] };
  return graph;
}

describe('FindUsagesDialogComponent', () => {
  it('should be defined', () => {
    expect(FindUsagesDialogComponent).toBeTruthy();
  });

  it('does not throw when a user extension group has no target ACC', () => {
    const database = new FindUsagesCcFlatNodeDatabase<CcFlatNode>(
      graphWithUserExtensionAssociationWithoutTargetAcc(), 'ACC', 1
    );

    expect(() => database.rootNode).not.toThrow();
    expect(database.rootNode.children).toEqual([]);
  });

  it('flattens children from a user extension group target ACC', () => {
    const database = new FindUsagesCcFlatNodeDatabase<CcFlatNode>(
      graphWithUserExtensionAssociationWithTargetAcc(), 'ACC', 1
    );
    const root = database.rootNode;
    const child = root.children[0];

    expect(root.children).toHaveLength(1);
    expect(child.name).toBe('Product Classification');
    expect(child.level).toBe(1);
    expect(child.parent).toBe(root);
  });

  describe('keyboard on a result row', () => {
    const row = document.createElement('div');
    const button = document.createElement('button');
    row.appendChild(button);

    const press = (key: string, target: HTMLElement, expanded: boolean, expandable = true) => {
      const node = {} as CcFlatNode;
      const dataSource = {
        isExpandable: () => expandable,
        isExpanded: () => expanded,
        toggle: vi.fn(),
      };
      const dialog = { dataSource, cursorNode: undefined as CcFlatNode, onClick: vi.fn() };
      const event = { key, target, currentTarget: row, preventDefault: vi.fn(), stopPropagation: vi.fn() };
      FindUsagesDialogComponent.prototype.keyNavigation.call(dialog, event as unknown as KeyboardEvent, node);
      return { dataSource, dialog, event };
    };

    it('expands a collapsed row with the Right arrow and collapses an expanded one with the Left arrow', () => {
      const right = press('ArrowRight', row, false);
      expect(right.dataSource.toggle).toHaveBeenCalledTimes(1);
      expect(right.event.preventDefault).toHaveBeenCalled();

      const left = press('ArrowLeft', row, true);
      expect(left.dataSource.toggle).toHaveBeenCalledTimes(1);
    });

    it('does not collapse an expanded row with the Right arrow, nor expand a collapsed one with the Left arrow', () => {
      expect(press('ArrowRight', row, true).dataSource.toggle).not.toHaveBeenCalled();
      expect(press('ArrowLeft', row, false).dataSource.toggle).not.toHaveBeenCalled();
      expect(press('ArrowRight', row, false, false).dataSource.toggle).not.toHaveBeenCalled();
    });

    it('leaves Tab, Shift+Tab and Escape to the browser and the dialog', () => {
      for (const key of ['Tab', 'Escape', ' ']) {
        const { event, dataSource } = press(key, row, false);
        expect(event.preventDefault).not.toHaveBeenCalled();
        expect(event.stopPropagation).not.toHaveBeenCalled();
        expect(dataSource.toggle).not.toHaveBeenCalled();
      }
    });

    it('leaves the keys of the expand button to the button', () => {
      for (const key of ['Enter', ' ', 'ArrowRight', 'Tab']) {
        const { event, dataSource, dialog } = press(key, button, false);
        expect(event.preventDefault).not.toHaveBeenCalled();
        expect(dataSource.toggle).not.toHaveBeenCalled();
        expect(dialog.onClick).not.toHaveBeenCalled();
      }
    });
  });
});
