import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { ElementRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { of, Subject } from 'rxjs';
import { AuthService } from '../../authentication/auth.service';
import { WebPageInfoService } from '../../basis/basis.service';
import { BieEditService } from '../../bie-management/bie-edit/domain/bie-edit.service';
import { CcNodeService } from '../../cc-management/domain/core-component-node.service';
import { BusinessTermUsage } from '../domain/business-term';
import { BusinessTermUsageTreeComponent, fitContexts, UsageTree, UsageTreeDataSource } from './business-term-usage-tree.component';

const DIR = 'src/app/business-term-management/business-term-usage-tree/business-term-usage-tree.component';

function usage(id: number): BusinessTermUsage {
  return {
    topLevelAsbiepId: id, propertyTerm: 'Purchase Order', version: '1.0', state: 'WIP', releaseId: 12, releaseNum: '10.12',
    owner: { userId: 1, loginId: 'owner', username: 'Owner' } as any,
    lastUpdated: { who: { userId: 2, loginId: 'updater', username: 'Updater' } as any, when: new Date('2026-01-01T00:00:00') },
    businessContexts: [],
    nodes: [
      {bieType: 'BBIE', bieId: 11, path: 'ASBIEP-1>ABIE-1>BBIE-11', hashPath: 'bbie-hash', name: 'Tax Identifier',
        assignments: [{ assignedBizTermId: 101, typeCode: 'Synonym', primaryIndicator: true }]},
      {bieType: 'ASBIE', bieId: 12, path: 'ASBIEP-1>ABIE-1>ASBIE-12', hashPath: 'asbie-hash', name: 'Party Header',
        assignments: [{ assignedBizTermId: 102, typeCode: null, primaryIndicator: false }]}
    ]
  };
}

/** The assigned nodes as the tree makes them: the ASBIEP and BBIEP of a node carry the hash path of the ASBIE and BBIE. */
function tree(u: BusinessTermUsage, rows = 3): UsageTree {
  return {
    dataSource: { data: new Array(rows) } as any,
    assigned: new Map(u.nodes.map(n => [n.bieType + '|' + n.hashPath, n.assignments]))
  };
}

describe('BusinessTermUsageTreeComponent', () => {
  function create(u: BusinessTermUsage = usage(77)): BusinessTermUsageTreeComponent {
    TestBed.configureTestingModule({
      providers: [
        { provide: ElementRef, useValue: new ElementRef(document.createElement('div')) },
        { provide: BieEditService, useValue: {} },
        { provide: CcNodeService, useValue: {} },
        { provide: AuthService, useValue: { getUserToken: () => ({}) } },
        { provide: WebPageInfoService, useValue: { getComponentStateColorSet: () => ({ background: '#000', font: '#fff' }) } },
      ]
    });
    const component = TestBed.runInInjectionContext(() => new BusinessTermUsageTreeComponent());
    component.usage = u;
    component.businessTerm = 'Order Number';
    return component;
  }

  afterEach(() => TestBed.resetTestingModule());

  // ----- the tree of a BIE -----

  it('loads the tree of a BIE once, when its row is expanded', () => {
    const component = create();
    const drawn = tree(component.usage);
    const toTree = vi.spyOn(component as any, 'toTree').mockReturnValue(of(drawn));

    component.expand();
    component.expand();

    expect(toTree).toHaveBeenCalledTimes(1);
    expect(component.tree).toBe(drawn);
    expect(component.loading).toBe(false);
  });

  it('does not load a BIE again while it is loading', () => {
    const component = create();
    const loaded = new Subject<UsageTree>();
    const toTree = vi.spyOn(component as any, 'toTree').mockReturnValue(loaded);

    component.expand();
    expect(component.loading).toBe(true);
    component.expand();
    expect(toTree).toHaveBeenCalledTimes(1);

    loaded.next(tree(component.usage));
    loaded.complete();
    expect(component.loading).toBe(false);
  });

  it('gives the tree a height of its rows, and no more than a cap, so that a long tree scrolls in itself', () => {
    const component = create();

    expect(component.height(tree(component.usage, 3))).toBe(3 * 36);
    expect(component.height(tree(component.usage, 500))).toBe(420);
  });

  // ----- the badges -----

  it('finds the assignments of a node through the hash path of its ASBIE or BBIE', () => {
    const component = create();
    component.tree = tree(component.usage);

    const bbie = component.assignmentsOf({ bieType: 'BBIEP', bbieHashPath: 'bbie-hash' } as any);
    const asbie = component.assignmentsOf({ bieType: 'ASBIEP', asbieHashPath: 'asbie-hash' } as any);

    expect(bbie).toEqual([{ assignedBizTermId: 101, typeCode: 'Synonym', primaryIndicator: true }]);
    expect(asbie).toEqual([{ assignedBizTermId: 102, typeCode: null, primaryIndicator: false }]);
  });

  it('has no badge before the BIE is loaded, on the way to an assigned node, nor on a node of another kind', () => {
    const component = create();
    expect(component.assignmentsOf({ bieType: 'BBIEP', bbieHashPath: 'bbie-hash' } as any)).toEqual([]);

    component.tree = tree(component.usage);
    expect(component.assignmentsOf({ bieType: 'ABIE' } as any)).toEqual([]);
    expect(component.assignmentsOf({ bieType: 'ASBIEP', asbieHashPath: 'not-assigned' } as any)).toEqual([]);
    expect(component.assignmentsOf({ bieType: 'BBIEP', bbieHashPath: 'asbie-hash' } as any)).toEqual([]);
  });

  it('keeps every assignment of a node, each with its own Preferred flag and Type Code', () => {
    const u = usage(1);
    u.nodes = [{
      bieType: 'BBIE', bieId: 11, path: 'p', hashPath: 'h', assignments: [
        { assignedBizTermId: 1, typeCode: 'Synonym', primaryIndicator: true },
        { assignedBizTermId: 2, typeCode: 'Legal', primaryIndicator: false }]
    }];
    const component = create(u);
    component.tree = tree(u);

    const badges = component.assignmentsOf({ bieType: 'BBIEP', bbieHashPath: 'h' } as any);

    expect(badges.map(b => [b.typeCode, b.primaryIndicator])).toEqual([['Synonym', true], ['Legal', false]]);
  });

  // ----- going to the node -----

  describe('clicking a node', () => {
    let open: ReturnType<typeof vi.spyOn>;
    let component: BusinessTermUsageTreeComponent;

    beforeEach(() => {
      open = vi.spyOn(window, 'open').mockImplementation(() => null);
      component = create(usage(77));
      component.tree = tree(component.usage);
    });

    afterEach(() => open.mockRestore());

    it('opens the BIE at the node that has the term, in a new tab', () => {
      component.open({ level: 3, bieType: 'BBIEP', bbieHashPath: 'bbie-hash', queryPath: 'ABIE-1>BBIE-11' } as any);

      expect(open).toHaveBeenCalledWith('/profile_bie/77/ABIE-1>BBIE-11', '_blank', 'noopener');
    });

    it('does not let the click go on to the row of the tree', () => {
      const stop = vi.fn();
      component.open({ level: 3, bieType: 'BBIEP', bbieHashPath: 'bbie-hash', queryPath: 'ABIE-1>BBIE-11' } as any, { stopPropagation: stop } as any);
      expect(stop).toHaveBeenCalled();
    });

    it('opens the BIE at an ASBIE that has the term', () => {
      component.open({ level: 2, bieType: 'ASBIEP', asbieHashPath: 'asbie-hash', queryPath: 'ABIE-1>ASBIE-12' } as any);

      expect(open).toHaveBeenCalledWith('/profile_bie/77/ABIE-1>ASBIE-12', '_blank', 'noopener');
    });

    it('opens the BIE itself from the top-level node', () => {
      component.open({ level: 0, bieType: 'ASBIEP', queryPath: 'ASBIEP-1' } as any);

      expect(open).toHaveBeenCalledWith('/profile_bie/77', '_blank', 'noopener');
    });

    it('opens the BIE from the icon of the row before the BIE is loaded, and does not expand the row', () => {
      const stop = vi.fn();
      const expand = vi.spyOn(component, 'expand');
      component.openBie({ stopPropagation: stop } as any);

      expect(open).toHaveBeenCalledWith('/profile_bie/77', '_blank', 'noopener');
      expect(stop).toHaveBeenCalled();
      expect(expand).not.toHaveBeenCalled();
    });

    it('says which nodes have the icon that opens the BIE: the top-level one and those that have the term, not those on the way', () => {
      expect(component.isLinkable({ level: 0, bieType: 'ASBIEP' } as any)).toBe(true);
      expect(component.isLinkable({ level: 3, bieType: 'BBIEP', bbieHashPath: 'bbie-hash' } as any)).toBe(true);
      expect(component.isLinkable({ level: 1, bieType: 'ABIE' } as any)).toBe(false);
      expect(component.isLinkable({ level: 2, bieType: 'ASBIEP', asbieHashPath: 'on-the-way' } as any)).toBe(false);
    });

    it('goes nowhere from a node that only leads to one that has the term', () => {
      component.open({ level: 1, bieType: 'ABIE', queryPath: 'ABIE-1' } as any);
      component.open({ level: 2, bieType: 'ASBIEP', asbieHashPath: 'on-the-way', queryPath: 'ABIE-1>ASBIE-2' } as any);

      expect(open).not.toHaveBeenCalled();
    });
  });

  // ----- expanding a row expands what is under it -----

  /** A data source of rows: a, a1, a1x, a2, b; the rows under a collapsed row are not in the data, as in the tree. */
  function dataSourceOf(): any {
    const all = [
      { name: 'a', level: 0, expandable: true, children: ['a1', 'a2'] },
      { name: 'a1', level: 1, expandable: true, children: ['a1x'] },
      { name: 'a1x', level: 2, expandable: true, children: ['a1xx'] },
      { name: 'a1xx', level: 3, expandable: false, children: [] },
      { name: 'a2', level: 1, expandable: false, children: [] },
      { name: 'b', level: 0, expandable: true, children: ['b1'] },
      { name: 'b1', level: 1, expandable: false, children: [] }
    ];
    const byName = new Map(all.map(n => [n.name, n]));
    const expanded = new Set<string>();
    const source: any = Object.create(UsageTreeDataSource.prototype);
    const visible = () => {
      const rows: typeof all = [];
      const add = (n: typeof all[number]) => { rows.push(n); if (expanded.has(n.name)) { n.children.forEach(c => add(byName.get(c)!)); } };
      all.filter(n => n.level === 0).forEach(add);
      return rows;
    };
    let overridden: typeof all | undefined;
    Object.defineProperty(source, 'data', {
      get: () => overridden ?? visible(),
      set: (value: typeof all) => { overridden = value; }
    });
    source.isExpandable = (n: any) => n.expandable;
    source.isExpanded = (n: any) => expanded.has(n.name);
    source.expand = (n: any) => { overridden = undefined; expanded.add(n.name); };
    source.collapse = (n: any) => { overridden = undefined; expanded.delete(n.name); n.children.forEach((c: string) => source.collapse(byName.get(c))); };
    source.rows = () => visible().map(n => n.name);
    source.byName = byName;
    return source;
  }

  it('expands all that is under a row, down to the leaves, when it is expanded again after it was collapsed', () => {
    const source = dataSourceOf();
    const a = source.byName.get('a');

    source.toggle(a);                                   // the first time
    expect(source.rows()).toEqual(['a', 'a1', 'a1x', 'a1xx', 'a2', 'b']);

    source.toggle(a);                                   // collapsed: its rows go
    expect(source.rows()).toEqual(['a', 'b']);

    source.toggle(a);                                   // expanded again: all of them are back, open
    expect(source.rows()).toEqual(['a', 'a1', 'a1x', 'a1xx', 'a2', 'b']);
  });

  it('expands a row in the middle of the tree with what is under it only, and leaves the rows after it alone', () => {
    const source = dataSourceOf();
    source.expand(source.byName.get('a'));              // a is open, its rows are closed
    source.toggle(source.byName.get('a1'));

    expect(source.rows()).toEqual(['a', 'a1', 'a1x', 'a1xx', 'a2', 'b']);
    expect(source.isExpanded(source.byName.get('b'))).toBe(false);
  });

  it('collapses an expanded row with what is under it, and does nothing for no row', () => {
    const source = dataSourceOf();
    source.toggle(source.byName.get('a'));
    source.toggle(source.byName.get('a'));
    expect(source.rows()).toEqual(['a', 'b']);
    expect(() => source.toggle(undefined)).not.toThrow();
  });

  it('rebuilds rows from the root on refilter while preserving expanded state, and auto-expands or refilters on searchText', () => {
    const source = dataSourceOf();
    const a = source.byName.get('a');

    // When collapsed, refilter(false) keeps it collapsed; refilter(true) expands it from the root.
    source.refilter(false);
    expect(source.isExpanded(a)).toBe(false);
    expect(source.data.map((n: any) => n.name)).toEqual(['a']);

    source.refilter(true);
    expect(source.isExpanded(a)).toBe(true);
    expect(source.rows()).toEqual(['a', 'a1', 'a1x', 'a1xx', 'a2', 'b']);

    // When already expanded, refilter(false) preserves its expanded state.
    a.expandable = true;
    source.refilter(false);
    expect(source.isExpanded(a)).toBe(true);
    expect(source.rows()).toEqual(['a', 'a1', 'a1x', 'a1xx', 'a2', 'b']);

    // ngOnInit auto-expands only when searchText matches an assigned child node (not when only root matches).
    const withoutQuery = create();
    const expandWithout = vi.spyOn(withoutQuery, 'expand');
    withoutQuery.ngOnInit();
    expect(expandWithout).not.toHaveBeenCalled();
    TestBed.resetTestingModule();

    const rootOnly = create();
    rootOnly.searchText = 'Order';
    const expandRootOnly = vi.spyOn(rootOnly, 'expand');
    rootOnly.ngOnInit();
    expect(expandRootOnly).not.toHaveBeenCalled();
    TestBed.resetTestingModule();

    const withQuery = create();
    withQuery.searchText = 'Identifier';
    const expandWith = vi.spyOn(withQuery, 'expand').mockImplementation(() => {});
    withQuery.ngOnInit();
    expect(expandWith).toHaveBeenCalledTimes(1);
    TestBed.resetTestingModule();

    // ngOnChanges expands an unloaded tree only when an assigned child node matches (ignoring firstChange),
    // and calls refilter(true/false) on a loaded tree.
    const unloaded = create();
    const expandUnloaded = vi.spyOn(unloaded, 'expand').mockImplementation(() => {});
    unloaded.searchText = 'Identifier';
    unloaded.ngOnChanges({ searchText: { currentValue: 'Identifier', previousValue: undefined, firstChange: true, isFirstChange: () => true } });
    expect(expandUnloaded).not.toHaveBeenCalled();
    unloaded.searchText = 'Order';
    unloaded.ngOnChanges({ searchText: { currentValue: 'Order', previousValue: '', firstChange: false, isFirstChange: () => false } });
    expect(expandUnloaded).not.toHaveBeenCalled();
    unloaded.searchText = 'Identifier';
    unloaded.ngOnChanges({ searchText: { currentValue: 'Identifier', previousValue: 'Order', firstChange: false, isFirstChange: () => false } });
    expect(expandUnloaded).toHaveBeenCalledTimes(1);
    TestBed.resetTestingModule();

    const loaded = create();
    const refilter = vi.fn();
    loaded.tree = { dataSource: { refilter } as any, assigned: new Map() };
    loaded.searchText = 'tax';
    loaded.ngOnChanges({ searchText: { currentValue: 'tax', previousValue: '', firstChange: false, isFirstChange: () => false } });
    expect(refilter).toHaveBeenCalledWith(true);
    loaded.searchText = 'Order';
    loaded.ngOnChanges({ searchText: { currentValue: 'Order', previousValue: 'tax', firstChange: false, isFirstChange: () => false } });
    expect(refilter).toHaveBeenCalledWith(false);
    loaded.searchText = '';
    loaded.ngOnChanges({ searchText: { currentValue: '', previousValue: 'Order', firstChange: false, isFirstChange: () => false } });
    expect(refilter).toHaveBeenCalledWith(false);
  });

  // ----- highlighting matched text in root and assigned nodes -----

  it('highlights matching root and assigned nodes under an active search, not intermediate ancestors or non-matching nodes', () => {
    const u = usage(77);
    u.displayName = 'My Purchase Order';
    const component = create(u);
    component.tree = tree(component.usage);
    component.searchText = '  Purchase  ';

    const rootNode = { level: 0, bieType: 'ASBIEP', name: 'Purchase Order', displayName: 'My Purchase Order' } as any;
    const ancestorNode = { level: 2, bieType: 'ASBIEP', asbieHashPath: 'on-the-way', name: 'Purchase Header' } as any;
    const assignedMatch = { level: 3, bieType: 'BBIEP', bbieHashPath: 'bbie-hash', name: 'Purchase Identifier' } as any;
    const assignedNonMatch = { level: 2, bieType: 'ASBIEP', asbieHashPath: 'asbie-hash', name: 'Tax Code' } as any;

    expect(component.isRootHighlighted).toBe(true);
    expect(component.rootHighlightKeyword).toBe('Purchase');

    expect(component.isHighlightedNode(rootNode)).toBe(true);
    expect(component.isHighlightedNode(ancestorNode)).toBe(false);
    expect(component.isHighlightedNode(assignedMatch)).toBe(true);
    expect(component.isHighlightedNode(assignedNonMatch)).toBe(false);

    expect(component.highlightKeywordFor(rootNode)).toBe('Purchase');
    expect(component.highlightKeywordFor(ancestorNode)).toBe('');
    expect(component.highlightKeywordFor(assignedMatch)).toBe('Purchase');
    expect(component.highlightKeywordFor(assignedNonMatch)).toBe('');

    component.searchText = '"My Purchase"';
    expect(component.isRootHighlighted).toBe(true);
    expect(component.rootHighlightKeyword).toBe('My Purchase');
    expect(component.highlightKeywordFor(rootNode)).toBe('My Purchase');
    expect(component.isHighlightedNode(assignedMatch)).toBe(false);

    component.searchText = '   ';
    expect(component.isRootHighlighted).toBe(false);
    expect(component.rootHighlightKeyword).toBe('');
    expect(component.isHighlightedNode(rootNode)).toBe(false);
    expect(component.isHighlightedNode(assignedMatch)).toBe(false);
    expect(component.highlightKeywordFor(assignedMatch)).toBe('');
  });

  // ----- the business contexts in the border -----

  const contexts = (...names: string[]) => names.map((name, i) => ({ businessContextId: i + 1, guid: 'g' + i, name }));
  /** Each badge is 100px wide with its gap, and the `+N` is 40. */
  const widthsOf = (all: ReturnType<typeof contexts>) => new Map(all.map(c => [c.businessContextId, 100] as [number, number]));
  const nobody = () => false;

  it('shows all the business contexts until the border is measured', () => {
    const many = usage(77);
    many.businessContexts = contexts('Retail', 'EU', 'Health', 'Energy', 'Banking');
    expect(create(many).shownContexts.length).toBe(5);
  });

  it('shows as many business contexts as fit in the border, and counts the others', () => {
    const all = contexts('Retail', 'EU', 'Health', 'Energy', 'Banking');
    const many = usage(77);
    many.businessContexts = all;
    const component = create(many);

    component.fitTo(340, widthsOf(all), 40);   // three with the "+2": 300 + 40
    expect(component.shownContexts.map(c => c.name)).toEqual(['Retail', 'EU', 'Health']);
    expect(component.hiddenContextCount).toBe(2);

    component.fitTo(500, widthsOf(all), 40);   // all five fit, and there is no "+N" to make room for
    expect(component.shownContexts.length).toBe(5);
    expect(component.hiddenContextCount).toBe(0);

    component.fitTo(450, widthsOf(all), 40);   // the five do not fit, four and the "+1" do: 400 + 40
    expect(component.shownContexts.length).toBe(4);
    expect(component.hiddenContextCount).toBe(1);

    component.fitTo(30, widthsOf(all), 40);    // not even the "+N": none
    expect(component.shownContexts).toEqual([]);
    expect(component.hiddenContextCount).toBe(5);
  });

  it('shows the highlighted business contexts first, wherever they are in the BIE, and in the order of the BIE', () => {
    const all = contexts('Retail', 'EU', 'Health', 'Energy', 'Banking');

    // Room for three: Banking is the fifth, and takes the place of the third.
    expect(fitContexts(all, c => c.name === 'Banking', widthsOf(all), 340, 40).map(c => c.name)).toEqual(['Retail', 'EU', 'Banking']);
    // More highlighted than fit: the first of them.
    expect(fitContexts(all, c => ['Energy', 'Banking', 'Retail', 'EU'].includes(c.name), widthsOf(all), 340, 40).map(c => c.name))
      .toEqual(['Retail', 'EU', 'Energy']);
    expect(fitContexts(all, nobody, widthsOf(all), 340, 40).map(c => c.name)).toEqual(['Retail', 'EU', 'Health']);
  });

  it('highlights the chosen business contexts of the BIE', () => {
    const many = usage(77);
    many.businessContexts = contexts('Retail', 'EU');
    const component = create(many);
    component.highlightedContexts = [2];

    expect(component.isHighlighted(many.businessContexts[1])).toBe(true);
    expect(component.isHighlighted(many.businessContexts[0])).toBe(false);
  });

  it('counts none as hidden for a BIE with none', () => {
    const none = create(usage(79));
    expect(none.shownContexts).toEqual([]);
    expect(none.hiddenContextCount).toBe(0);
  });

  // ----- how it looks: the template and the style sheet -----

  describe('page', () => {
    const html = readFileSync(join(process.cwd(), DIR + '.html'), 'utf8');
    const css = readFileSync(join(process.cwd(), DIR + '.css'), 'utf8');
    const ts = readFileSync(join(process.cwd(), DIR + '.ts'), 'utf8');

    it('draws the tree with the sheet and the decorations of the tree of the BIE editor', () => {
      expect(ts).toContain("'../../common/tree-viewport/tree-viewport.component.css'");
      expect(html).toContain('<score-tree-viewport');
      expect(ts).toContain('new CardinalityDecorator');
      expect(ts).toContain('new BieStatusDecorator');
      expect(ts).toContain('BieFlatNodeDatabase');
      expect(ts).toContain('BieFlatNodeDataSource');

      // Not one rule changes the size, the weight or the font of a row of the tree: only the colour of the text.
      const rowRules = [...css.matchAll(/\.bt-usage-tree \.mat-tree-node\s*\{([^}]*)\}/g)].map(m => m[1]);
      expect(rowRules.length).toBe(1);
      expect(rowRules[0]).toMatch(/color:/);
      expect(rowRules[0]).not.toMatch(/font|height|padding|margin|line-height/);
    });

    it('shows the badge of an assignment with a star for the preferred one, and the Type Code', () => {
      expect(html).toContain('@for (assignment of assignmentsOf(node); track assignment.assignedBizTermId)');
      expect(html).toMatch(/@if \(assignment\.primaryIndicator\)[\s\S]*?star/);
      expect(html).toContain('Preferred business term');
      expect(html).toMatch(/@if \(assignment\.typeCode\)[\s\S]*?\{\{ assignment\.typeCode \}\}/);
      expect(html).toContain('{{ businessTerm }}');
    });

    it('shows the business contexts of the BIE as badges beside the release in its border', () => {
      expect(html).toMatch(/<legend>\s*<span class="bt-usage-release">\{\{ usage\.releaseNum \}\}<\/span>\s*@for \(businessContext of shownContexts/);
      expect(html).toContain('class="bt-usage-context"');
      expect(css).toMatch(/\.bt-usage-tree legend \.bt-usage-context\s*\{[^}]*border-radius/);
    });

    it('measures the badges in a copy that is drawn but not seen, to know how many fit', () => {
      expect(html).toMatch(/<div class="bt-usage-context-measure"[\s\S]*\[attr\.data-id\]="businessContext\.businessContextId"[\s\S]*\+99/);
      expect(css).toMatch(/\.bt-usage-context-measure\s*\{[^}]*visibility:\s*hidden/);
    });

    it('puts the icon after the cardinality of the node (the decorations), and before the badges of the term', () => {
      const decorations = html.indexOf('<score-tree-decorations');
      const icon = html.indexOf('class="bt-usage-open"');
      const badges = html.indexOf('@for (assignment of assignmentsOf(node)');
      expect(decorations).toBeGreaterThan(-1);
      expect(icon).toBeGreaterThan(decorations);
      expect(badges).toBeGreaterThan(icon);
    });

    it('links from an icon beside the text of a node, before the BIE is loaded and after, and from nothing else', () => {
      // After: the icon opens the BIE at the node; the tree viewport does not take a click on the row for one, nor does the text.
      expect(html).not.toContain('(nodeClick)');
      expect(html).toMatch(/@if \(isLinkable\(node\)\) \{\s*<mat-icon class="bt-usage-open"[\s\S]*?\(click\)="open\(node, \$event\)"[\s\S]*?>open_in_new<\/mat-icon>/);
      expect(html).not.toMatch(/<span class="node-label[^>]*\(click\)/);
      // Before: the icon of the row opens it (and does not expand it); the chevron and the rest of the row expand.
      expect(html).toMatch(/<span class="node-label asbiep"\s+\[class\.inside\]="isRootHighlighted"\s+\[innerHTML\]="\(usage\.displayName \? usage\.displayName : usage\.propertyTerm\) \| highlight : rootHighlightKeyword : \['bg-warning'\]"><\/span>\s*<mat-icon class="bt-usage-open"[\s\S]*?\(click\)="openBie\(\$event\)"/);
      expect(html).toContain('(click)="expand()"');
      expect(html).toContain('aria-label="Open in a new tab"');
      // The hand is on the icon, not on the row nor the text, and nothing is underlined.
      expect(css).toMatch(/\.bt-usage-tree \.mat-tree-node\s*\{[^}]*cursor:\s*default/);
      expect(css).toMatch(/\.node-label\s*\{[^}]*cursor:\s*default/);
      expect(css).toMatch(/\.bt-usage-open\s*\{[^}]*cursor:\s*pointer/);
      expect(css).not.toMatch(/linkable/);
      expect(css).not.toMatch(/text-decoration:\s*underline/);
    });

    it('shows the release, the state, who updated the BIE and when, as the BIE list does', () => {
      expect(html).toContain('{{ usage.releaseNum }}');
      expect(html).toContain("usage.lastUpdated.when | date: 'yyyy-MM-dd HH:mm'");
      expect(html).toContain('{{ usage.lastUpdated.who.loginId }}');
      expect(html).toContain('{{ usage.state }}');
      expect(html).toContain('webPageInfo.getComponentStateColorSet(usage.state)');
    });

    it('puts who updated it and when above the tree, at the left, in a narrow place', () => {
      const narrow = css.slice(css.indexOf('@container (max-width: 480px)'));
      expect(narrow).toContain('position: static');
      expect(narrow).toMatch(/\.bt-usage-header\s*\{[^}]*justify-content:\s*flex-start/);
      expect(narrow).toMatch(/\.bt-usage-updated\s*\{[^}]*text-align:\s*left/);
      // And at the right end of the root row of the tree when it is wide.
      expect(css).toMatch(/\.bt-usage-tree \.bt-usage-header\s*\{[^}]*position:\s*absolute[^}]*right:\s*8px/);
      // It follows the width of the place it is in, not the window.
      expect(css).toMatch(/score-business-term-usage-tree\s*\{[^}]*container-type:\s*inline-size/);
    });

    it('highlights matched text inside assigned node labels with the highlight pipe', () => {
      expect(html).toContain('[class.inside]="isHighlightedNode(node)"');
      expect(html).toContain('[innerHTML]="(node.displayName ? node.displayName : node.name) | highlight : highlightKeywordFor(node) : [\'bg-warning\']"');
    });
  });
});
