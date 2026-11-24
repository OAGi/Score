import {CommonModule} from '@angular/common';
import {ChangeDetectionStrategy, Component, inject, Input, OnInit, ViewEncapsulation, AfterViewInit, OnDestroy, ElementRef, NgZone} from '@angular/core';
import {forkJoin, Observable, of} from 'rxjs';
import {finalize, map, switchMap} from 'rxjs/operators';
import {WebPageInfoService} from '../../basis/basis.service';
import {AuthService} from '../../authentication/auth.service';
import {BieEditAbieNode} from '../../bie-management/bie-edit/domain/bie-edit-node';
import {BieEditService} from '../../bie-management/bie-edit/domain/bie-edit.service';
import {
  AsbiepFlatNode,
  BbiepFlatNode,
  BieFlatNode,
  BieFlatNodeDatabase,
  BieFlatNodeDataSource
} from '../../bie-management/domain/bie-flat-tree';
import {BieStatusDecorator} from '../../bie-management/domain/bie-tree-decorators';
import {MaterialModule} from '../../material.module';
import {TreeNodeDecorationsComponent} from '../../common/tree-viewport/tree-node-decorations.component';
import {TreeViewportComponent} from '../../common/tree-viewport/tree-viewport.component';
import {CcNodeService} from '../../cc-management/domain/core-component-node.service';
import {CardinalityDecorator} from '../../common/tree-viewport/cardinality-decorator';
import {TreeNodeDecorator} from '../../common/tree-viewport/tree-decorator';
import {TreeNodeFilter} from '../../common/tree-viewport/tree-filter';
import {BusinessContextSummary} from '../../context-management/business-context/domain/business-context';
import {BusinessTermUsage, BusinessTermUsageAssignment, BusinessTermUsageNode} from '../domain/business-term';

const ASSIGNED_FILTER = 'businessTermAssigned';
const ROW_HEIGHT = 36;
const MAX_TREE_HEIGHT = 420;

/** The key of an assigned node in the tree: the row of the ASBIE or BBIE that the business term is assigned to. */
function rowKey(bieType: string, hashPath: string): string {
  return bieType + '|' + hashPath;
}

function keyOfNode(node: BieFlatNode): string | undefined {
  switch (node.bieType) {
    case 'ASBIEP':
      return rowKey('ASBIE', (node as AsbiepFlatNode).asbieHashPath);
    case 'BBIEP':
      return rowKey('BBIE', (node as BbiepFlatNode).bbieHashPath);
    default:
      return undefined;
  }
}

/** Only the nodes that the business term is assigned to stay, and the way to them. */
class AssignedNodeFilter implements TreeNodeFilter<BieFlatNode> {
  readonly id = ASSIGNED_FILTER;
  active = false;
  readonly keepAncestors = true;

  constructor(private readonly assigned: ReadonlyMap<string, BusinessTermUsageAssignment[]>) {
  }

  accepts(node: BieFlatNode): boolean {
    const key = keyOfNode(node);
    return key !== undefined && this.assigned.has(key);
  }
}

/**
 * The business contexts to show in a border that has room for `available` px: the highlighted ones first, then the others in
 * the order the BIE has them, as many as fit with the `+N` that says how many are left; the ones shown are in the order of the BIE.
 */
export function fitContexts(all: BusinessContextSummary[], highlighted: (c: BusinessContextSummary) => boolean,
                            widths: ReadonlyMap<number, number>, available: number, more: number): BusinessContextSummary[] {
  const priority = [...all.filter(highlighted), ...all.filter(c => !highlighted(c))];
  for (let count = all.length; count > 0; count--) {
    const chosen = priority.slice(0, count);
    const width = chosen.reduce((sum, c) => sum + (widths.get(c.businessContextId) ?? 0), 0) + (count < all.length ? more : 0);
    if (width <= available) {
      return all.filter(c => chosen.includes(c));
    }
  }
  return [];
}

/** The gap before each badge in the border, which is part of the room that it takes. */
const BADGE_GAP = 6;

/**
 * The rows of the tree of a BIE here: expanding a row expands all that is under it, down to the leaves, as the tree is when it is
 * first drawn (the data source of the BIE editor collapses the rows under a row that is collapsed, so they would come back closed).
 */
export class UsageTreeDataSource extends BieFlatNodeDataSource<BieFlatNode> {
  override toggle(node: BieFlatNode): void {
    if (!node) {
      return;
    }
    if (this.isExpanded(node)) {
      this.collapse(node);
      return;
    }
    this.expand(node);
    // The rows under the node are the ones that follow it, deeper than it: each is expanded as it is met, which shows its own rows.
    for (let i = this.data.indexOf(node) + 1; i > 0 && i < this.data.length && this.data[i].level > node.level; i++) {
      const row = this.data[i];
      if (this.isExpandable(row) && !this.isExpanded(row)) {
        this.expand(row);
      }
    }
  }
}

/** The BIE of a top-level ASBIEP drawn as the BIE editor draws it, with only what the business term is assigned to. */
export interface UsageTree {
  dataSource: BieFlatNodeDataSource<BieFlatNode>;
  assigned: ReadonlyMap<string, BusinessTermUsageAssignment[]>;
}

/**
 * A top-level BIE that a business term is assigned in: drawn as one row until the user expands it, and then loaded as the
 * tree of the BIE editor with only the nodes that have the term (and the way to them), each with a badge of the term.
 */
@Component({
  selector: 'score-business-term-usage-tree',
  imports: [CommonModule, MaterialModule, TreeViewportComponent, TreeNodeDecorationsComponent],
  templateUrl: './business-term-usage-tree.component.html',
  // The tree's own sheet (the one `score-tree-viewport` brings along, not view-encapsulated) is also the one of the rows drawn
  // before any tree is: it is added to the page when the first tree is made, which is too late for them.
  styleUrls: ['../../common/tree-viewport/tree-viewport.component.css', './business-term-usage-tree.component.css'],
  encapsulation: ViewEncapsulation.None,
  changeDetection: ChangeDetectionStrategy.Eager
})
export class BusinessTermUsageTreeComponent implements OnInit, AfterViewInit, OnDestroy {
  private bieEditService = inject(BieEditService);
  private ccNodeService = inject(CcNodeService);
  private auth = inject(AuthService);
  private host = inject(ElementRef<HTMLElement>);
  private zone = inject(NgZone);
  private resizeObserver?: ResizeObserver;
  readonly webPageInfo = inject(WebPageInfoService);

  @Input({required: true}) usage: BusinessTermUsage;
  /** The name of the business term that the badges show. */
  @Input({required: true}) businessTerm: string;

  /** The business contexts that are chosen in the filter above: their badges are highlighted, and are always among those shown. */
  @Input() highlightedContexts: readonly number[] = [];

  isHighlighted(businessContext: BusinessContextSummary): boolean {
    return this.highlightedContexts.includes(businessContext.businessContextId);
  }

  /** What the border has room for, as measured: the room for the badges and the width of each (with its gap), and of the `+N`. */
  private room?: { available: number; widths: ReadonlyMap<number, number>; more: number };

  /** Called with the measures of the border; the badges shown are then those that fit. */
  fitTo(available: number, widths: ReadonlyMap<number, number>, more: number): void {
    this.room = {available, widths, more};
  }

  /** The business contexts shown beside the release: as many as fit in the border (all of them until it is measured). */
  get shownContexts(): BusinessContextSummary[] {
    const all = this.usage.businessContexts ?? [];
    return this.room
      ? fitContexts(all, c => this.isHighlighted(c), this.room.widths, this.room.available, this.room.more)
      : all;
  }

  get hiddenContextCount(): number {
    return Math.max(0, (this.usage.businessContexts ?? []).length - this.shownContexts.length);
  }

  loading = false;
  tree?: UsageTree;

  /** The same as the tree of the BIE editor shows after the names of the nodes. */
  readonly cardinality = new CardinalityDecorator<BieFlatNode>(
    {userToken: () => this.auth.getUserToken(), key: 'BIE-Settings-Hide-Cardinality'});
  readonly decorators: TreeNodeDecorator<BieFlatNode>[] = [
    // The top-level ASBIEP is always 1..1, and its row is drawn before the BIE is loaded, without it.
    {decorationsFor: node => node.level === 0 ? [] : this.cardinality.decorationsFor(node)},
    new BieStatusDecorator((node, event) => event.stopPropagation())];

  ngOnInit(): void {
    this.cardinality.restore();
  }

  ngAfterViewInit(): void {
    if (typeof ResizeObserver === 'undefined') {
      return;
    }
    // The room in the border follows the width of the dialog: measured again whenever it changes (and once when it is first drawn).
    this.resizeObserver = new ResizeObserver(() => this.zone.run(() => this.measure()));
    this.resizeObserver.observe(this.host.nativeElement.querySelector('fieldset'));
  }

  ngOnDestroy(): void {
    this.resizeObserver?.disconnect();
  }

  /** Measures the border and the badges (the hidden copy of them that is always drawn), and gives the result to `fitTo`. */
  private measure(): void {
    const root: HTMLElement = this.host.nativeElement;
    const fieldset = root.querySelector('fieldset');
    const release = root.querySelector<HTMLElement>('.bt-usage-release');
    const copies = Array.from(root.querySelectorAll<HTMLElement>('.bt-usage-context-measure .bt-usage-context[data-id]'));
    const more = root.querySelector<HTMLElement>('.bt-usage-context-measure .bt-usage-context-more');
    if (!fieldset || !release || !more) {
      return;
    }
    // Of the border: the legend's own margin (8) and padding (12), and a little room before the end of the line.
    const available = fieldset.clientWidth - 8 - 12 - 16 - release.offsetWidth - 4;
    const widths = new Map(copies.map(e => [Number(e.dataset['id']), e.offsetWidth + BADGE_GAP]));
    this.fitTo(available, widths, more.offsetWidth + BADGE_GAP);
  }

  /** Loads the BIE of the row, and draws it in place of the row. */
  expand(): void {
    if (this.loading || this.tree) {
      return;
    }
    this.loading = true;
    this.toTree(this.usage).pipe(finalize(() => this.loading = false)).subscribe(tree => this.tree = tree);
  }

  /** Whether a node has the icon that opens the BIE at it: its top-level ASBIEP has, and a node that the term is assigned to. */
  isLinkable(node: BieFlatNode): boolean {
    return node.level === 0 || this.assignmentsOf(node).length > 0;
  }

  /** Opens the BIE from the icon of its row before it is loaded; the click does not expand the row. */
  openBie(event: Event): void {
    event.stopPropagation();
    window.open('/profile_bie/' + this.usage.topLevelAsbiepId, '_blank', 'noopener');
  }

  /** Opens the BIE at the node in a new tab: its top-level ASBIEP opens the BIE, a node that the term is assigned to opens at the node. */
  open(node: BieFlatNode, event?: Event): void {
    event?.stopPropagation();
    if (!this.isLinkable(node)) {
      return;
    }
    const url = '/profile_bie/' + this.usage.topLevelAsbiepId + (node.level > 0 ? '/' + node.queryPath : '');
    window.open(url, '_blank', 'noopener');
  }

  height(tree: UsageTree): number {
    return Math.min(tree.dataSource.data.length * ROW_HEIGHT, MAX_TREE_HEIGHT);
  }

  assignmentsOf(node: BieFlatNode): BusinessTermUsageAssignment[] {
    const key = keyOfNode(node);
    return key === undefined || !this.tree ? [] : (this.tree.assigned.get(key) ?? []);
  }

  private toTree(usage: BusinessTermUsage): Observable<UsageTree> {
    const id = usage.topLevelAsbiepId;
    return forkJoin([
      this.bieEditService.getGraphNode(id),
      this.bieEditService.getUsedBieList(id),
      this.bieEditService.getRefBieList(id),
      this.bieEditService.getRootNode(id)
    ]).pipe(
      switchMap(([ccGraph, usedBieList, refBieList, root]) => {
        const rootNode = new BieEditAbieNode(root);
        rootNode.reset();
        const database = new BieFlatNodeDatabase<BieFlatNode>(ccGraph, rootNode, id, usedBieList, refBieList);
        const based = rootNode.basedTopLevelAsbiepId
          ? this.bieEditService.getUsedBieList(rootNode.basedTopLevelAsbiepId).pipe(
            map(baseUsedBieList => database.setBaseUsedBieList(baseUsedBieList)))
          : of(undefined);
        return based.pipe(map(() => database));
      }),
      map(database => this.draw(usage, database))
    );
  }

  /** Loads the tree down to the assigned nodes, then lets only them and the way to them stay, all expanded. */
  private draw(usage: BusinessTermUsage, database: BieFlatNodeDatabase<BieFlatNode>): UsageTree {
    const assigned = new Map<string, BusinessTermUsageAssignment[]>(
      usage.nodes.map((node: BusinessTermUsageNode) => [rowKey(node.bieType, node.hashPath), node.assignments]));

    const dataSource = new UsageTreeDataSource(database, this.bieEditService, this.ccNodeService);
    dataSource.init();

    // The filters keep the way to an assigned node only where the children are loaded, so load the branches that lead to one.
    const paths = usage.nodes.map(node => node.path);
    const load = (node: BieFlatNode) => {
      if (!paths.some(path => path.startsWith(node.path + '>'))) {
        return;
      }
      database.children(node).forEach(load);
    };
    load(dataSource.data[0]);

    database.filters.add(new AssignedNodeFilter(assigned));
    database.filters.setActive(ASSIGNED_FILTER, true);

    // Expand what leads to an assigned node: the rows are what the filter lets stay, so each one that has children is on the way.
    for (let i = 0; i < dataSource.data.length; i++) {
      const node = dataSource.data[i];
      if (dataSource.isExpandable(node) && !dataSource.isExpanded(node)) {
        dataSource.expand(node);
      }
    }
    return {dataSource, assigned};
  }
}
