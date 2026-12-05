import { describe, expect, it } from 'vitest';
import { CcFlatNodeDatabase } from './cc-flat-tree';
import { CcGraph } from './core-component-node';
import { ShortTag, Tag } from '../../tag-management/domain/tag';

const shortTag = (tagId: number, name: string): ShortTag =>
  ({ tagId, name, textColor: '#000000', backgroundColor: '#FFFFFF' });

function graph(): CcGraph {
  return {
    graph: {
      nodes: {
        'ASCCP-1': {
          type: 'ASCCP', manifestId: 1, deprecated: false, state: 'WIP',
          tagList: [shortTag(10, 'first'), shortTag(20, 'second')]
        },
        'ACC-2': { type: 'ACC', manifestId: 2, deprecated: false, state: 'WIP', tagList: [shortTag(20, 'second')] },
        'BCCP-3': { type: 'BCCP', manifestId: 3, deprecated: false, state: 'WIP' }
      },
      edges: {}
    }
  };
}

describe('CcFlatNodeDatabase.syncTags', () => {
  it('shows a renamed or recolored tag as it is now', () => {
    const ccGraph = graph();
    const database = new CcFlatNodeDatabase(ccGraph, 'ASCCP', 1);

    database.syncTags([
      { tagId: 10, name: 'first', textColor: '#000000', backgroundColor: '#FFFFFF' } as Tag,
      { tagId: 20, name: 'second v2', textColor: '#111111', backgroundColor: '#222222' } as Tag
    ]);

    const renamed = { tagId: 20, name: 'second v2', textColor: '#111111', backgroundColor: '#222222' };
    expect(ccGraph.graph.nodes['ASCCP-1'].tagList).toEqual([shortTag(10, 'first'), renamed]);
    expect(ccGraph.graph.nodes['ACC-2'].tagList).toEqual([renamed]);
  });

  it('removes a discarded tag from every component and leaves a component without tags alone', () => {
    const ccGraph = graph();
    const database = new CcFlatNodeDatabase(ccGraph, 'ASCCP', 1);

    database.syncTags([{ tagId: 10, name: 'first', textColor: '#000000', backgroundColor: '#FFFFFF' } as Tag]);

    expect(ccGraph.graph.nodes['ASCCP-1'].tagList).toEqual([shortTag(10, 'first')]);
    expect(ccGraph.graph.nodes['ACC-2'].tagList).toEqual([]);
    expect(ccGraph.graph.nodes['BCCP-3'].tagList).toBeUndefined();
  });
});
