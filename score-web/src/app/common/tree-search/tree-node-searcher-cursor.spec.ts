import { TreeNodeSearcher } from './tree-node-searcher';

interface Node {
  name: string;
  parent?: Node;
  children: Node[];
  expanded: boolean;
}

function node(name: string, parent?: Node): Node {
  const created: Node = { name, parent, children: [], expanded: false };
  parent?.children.push(created);
  return created;
}

describe('TreeNodeSearcher cursor movement', () => {
  // root > [a > [a1], b]
  function tree() {
    const root = node('root');
    const a = node('a', root);
    const a1 = node('a1', a);
    const b = node('b', root);
    root.expanded = true;
    const rows = (n: Node): Node[] => [n, ...(n.expanded ? n.children.flatMap(rows) : [])];
    const dataSource = {
      get data() {
        return rows(root);
      },
      isExpanded: (n: Node) => n.expanded,
      expandTo: (n: Node) => {
        for (let current = n; current; current = current.parent) {
          current.expanded = true;
        }
      }
    };
    const searcher = Object.create(TreeNodeSearcher.prototype) as any;
    searcher.dataSource = dataSource;
    searcher.visibleIndex = (n: Node) => dataSource.data.indexOf(n);
    return { searcher, a, a1, b, root };
  }

  it('steps over a collapsed node without expanding it', () => {
    const { searcher, a, b, root } = tree();

    expect(searcher.next(a)).toBe(b);
    expect(searcher.prev(a)).toBe(root);
    expect(a.expanded).toBe(false);
  });

  it('opens the ancestors of a hidden node, not the node itself', () => {
    const { searcher, a, a1, b } = tree();

    expect(searcher.next(a1)).toBe(b);
    expect(a.expanded).toBe(true);
    expect(a1.expanded).toBe(false);
  });
});
