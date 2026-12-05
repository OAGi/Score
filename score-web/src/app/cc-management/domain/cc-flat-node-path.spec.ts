import { AsccpFlatNode, BccpFlatNode } from './cc-flat-tree';

describe('path of a flat node without its association (Where Used rows)', () => {
  const parent = { path: 'ACC-1' } as any;

  it('leaves the missing ASCC out', () => {
    const node = new AsccpFlatNode({ manifestId: 2 } as any);
    node.parent = parent;

    expect(node.path).toBe('ACC-1>ASCCP-2');
    expect(node.hashPath).toBeTruthy();
  });

  it('leaves the missing BCC out', () => {
    const node = new BccpFlatNode({ manifestId: 3 } as any, undefined);
    node.parent = parent;

    expect(node.path).toBe('ACC-1>BCCP-3');
  });
});
