import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, Input, OnChanges, OnInit, SimpleChanges, ViewEncapsulation, AfterViewInit, OnDestroy, ElementRef, NgZone } from '@angular/core';
import { forkJoin, Observable, of, Subscription } from 'rxjs';
import { finalize, map, switchMap } from 'rxjs/operators';
import { WebPageInfoService } from '../../basis/basis.service';
import { AuthService } from '../../authentication/auth.service';
import { isQuoted, matchesName } from '../../common/list-search/name-search';
import { HighlightSearch } from '../../common/utility';
import { BieEditAbieNode } from '../../bie-management/bie-edit/domain/bie-edit-node';
import { BieEditService } from '../../bie-management/bie-edit/domain/bie-edit.service';
import {
  AsbiepFlatNode,
  BbiepFlatNode,
  BieFlatNode,
  BieFlatNodeDatabase,
  BieFlatNodeDataSource
} from '../../bie-management/domain/bie-flat-tree';
import { BieStatusDecorator } from '../../bie-management/domain/bie-tree-decorators';

import { TreeNodeDecorationsComponent } from '../../common/tree-viewport/tree-node-decorations.component';
import { TreeViewportComponent } from '../../common/tree-viewport/tree-viewport.component';
import { CcNodeService } from '../../cc-management/domain/core-component-node.service';
import { CardinalityDecorator } from '../../common/tree-viewport/cardinality-decorator';
import { TreeNodeDecorator } from '../../common/tree-viewport/tree-decorator';
import { TreeNodeFilter } from '../../common/tree-viewport/tree-filter';
import { BusinessContextSummary } from '../../context-management/business-context/domain/business-context';
import { BusinessTermUsage, BusinessTermUsageAssignment, BusinessTermUsageNode } from '../domain/business-term';
import { A11yModule } from '@angular/cdk/a11y';
import { BidiModule } from '@angular/cdk/bidi';
import { ObserversModule } from '@angular/cdk/observers';
import { OverlayModule } from '@angular/cdk/overlay';
import { PlatformModule } from '@angular/cdk/platform';
import { PortalModule } from '@angular/cdk/portal';
import { ScrollingModule } from '@angular/cdk/scrolling';
import { CdkStepperModule } from '@angular/cdk/stepper';
import { CdkTableModule } from '@angular/cdk/table';
import { MatAutocompleteModule } from '@angular/material/autocomplete';
import { MatBadgeModule } from '@angular/material/badge';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatCardModule } from '@angular/material/card';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatChipsModule } from '@angular/material/chips';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MatDialogModule } from '@angular/material/dialog';
import { MatExpansionModule } from '@angular/material/expansion';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatGridListModule } from '@angular/material/grid-list';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatListModule } from '@angular/material/list';
import { MatMenuModule } from '@angular/material/menu';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatRadioModule } from '@angular/material/radio';
import { MatRippleModule } from '@angular/material/core';
import { MatSelectModule } from '@angular/material/select';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatSliderModule } from '@angular/material/slider';
import { MatSortModule } from '@angular/material/sort';
import { MatSnackBarModule } from '@angular/material/snack-bar';
import { MatStepperModule } from '@angular/material/stepper';
import { MatTableModule } from '@angular/material/table';
import { MatMultiSortModule } from 'ngx-mat-multi-sort';

import { MatTreeModule } from '@angular/material/tree';
import { MatPaginatorModule } from '@angular/material/paginator';
import { MatTabsModule } from '@angular/material/tabs';
import { MatToolbarModule } from '@angular/material/toolbar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatNativeDateModule } from '@angular/material/core';
import { MatIconButtonSizesModule } from 'mat-icon-button-sizes';
import { NgxMatSelectSearchModule } from 'ngx-mat-select-search';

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

/** Only the nodes that the business term is assigned to (filtered by search query when any child node matches) stay, and the way to them. */
class AssignedNodeFilter implements TreeNodeFilter<BieFlatNode> {
  readonly id = ASSIGNED_FILTER;
  active = false;
  readonly keepAncestors = true;

  constructor(private readonly assigned: ReadonlyMap<string, BusinessTermUsageAssignment[]>,
              private readonly query: () => string,
              private readonly filterChildren: () => boolean) {
  }

  accepts(node: BieFlatNode): boolean {
    const key = keyOfNode(node);
    if (key === undefined || !this.assigned.has(key)) {
      return false;
    }
    if (!this.filterChildren()) {
      return true;
    }
    const query = this.query().trim();
    return !query || matchesName(query, node.displayName, node.name);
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
  /** Rebuilds the rows from the root after the search filter changes, expanding from the root when `forceExpand` is set or it was already expanded. */
  refilter(forceExpand = false): void {
    const root = this.data[0];
    if (!root) {
      return;
    }
    const shouldExpand = forceExpand || this.isExpanded(root);
    this.collapse(root);
    root.expandable = undefined;
    this.data = [root];
    if (shouldExpand) {
      this.toggle(root);
    }
  }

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
  changeDetection: ChangeDetectionStrategy.Eager,
  encapsulation: ViewEncapsulation.None,
  imports: [A11yModule, BidiModule, ObserversModule, OverlayModule, PlatformModule, PortalModule, ScrollingModule, CdkStepperModule, CdkTableModule, MatAutocompleteModule, MatBadgeModule, MatButtonModule, MatButtonToggleModule, MatCardModule, MatCheckboxModule, MatChipsModule, MatDatepickerModule, MatDialogModule, MatExpansionModule, MatFormFieldModule, MatGridListModule, MatIconModule, MatInputModule, MatListModule, MatMenuModule, MatProgressBarModule, MatProgressSpinnerModule, MatRadioModule, MatRippleModule, MatSelectModule, MatSidenavModule, MatSlideToggleModule, MatSliderModule, MatSortModule, MatSnackBarModule, MatStepperModule, MatTableModule, MatMultiSortModule, MatTreeModule, MatPaginatorModule, MatTabsModule, MatToolbarModule, MatTooltipModule, MatNativeDateModule, MatIconButtonSizesModule, NgxMatSelectSearchModule, CommonModule, TreeViewportComponent, TreeNodeDecorationsComponent, HighlightSearch],
  selector: 'score-business-term-usage-tree',
  // The tree's own sheet (the one `score-tree-viewport` brings along, not view-encapsulated) is also the one of the rows drawn
  // before any tree is: it is added to the page when the first tree is made, which is too late for them.
  styleUrls: ['../../common/tree-viewport/tree-viewport.component.css', './business-term-usage-tree.component.css'],
  templateUrl: './business-term-usage-tree.component.html'
})
export class BusinessTermUsageTreeComponent implements OnInit, OnChanges, AfterViewInit, OnDestroy {
  private bieEditService = inject(BieEditService);
  private ccNodeService = inject(CcNodeService);
  private auth = inject(AuthService);
  private host = inject(ElementRef<HTMLElement>);
  private zone = inject(NgZone);
  private resizeObserver?: ResizeObserver;
  private expandSub?: Subscription;
  readonly webPageInfo = inject(WebPageInfoService);

  @Input({ required: true }) usage: BusinessTermUsage;
  /** The name of the business term that the badges show. */
  @Input({ required: true }) businessTerm: string;

  /** The business contexts that are chosen in the filter above: their badges are highlighted, and are always among those shown. */
  @Input() highlightedContexts: readonly number[] = [];

  /** Search text entered in the parent dialog: only assigned nodes whose name or displayName matches stay in the expanded tree. */
  @Input() searchText = '';

  isHighlighted(businessContext: BusinessContextSummary): boolean {
    return this.highlightedContexts.includes(businessContext.businessContextId);
  }

  /** What the border has room for, as measured: the room for the badges and the width of each (with its gap), and of the `+N`. */
  private room?: { available: number; widths: ReadonlyMap<number, number>; more: number };

  /** Called with the measures of the border; the badges shown are then those that fit. */
  fitTo(available: number, widths: ReadonlyMap<number, number>, more: number): void {
    this.room = { available, widths, more };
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
    { userToken: () => this.auth.getUserToken(), key: 'BIE-Settings-Hide-Cardinality' });
  readonly decorators: TreeNodeDecorator<BieFlatNode>[] = [
    // The top-level ASBIEP is always 1..1, and its row is drawn before the BIE is loaded, without it.
    { decorationsFor: node => node.level === 0 ? [] : this.cardinality.decorationsFor(node) },
    new BieStatusDecorator((node, event) => event.stopPropagation())];

  ngOnInit(): void {
    this.cardinality.restore();
    if (this.hasMatchingAssignedNode()) {
      this.expand();
    }
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (!changes['searchText'] || changes['searchText'].firstChange) {
      return;
    }
    const expandForChild = this.hasMatchingAssignedNode();
    if (this.tree) {
      (this.tree.dataSource as UsageTreeDataSource).refilter?.(expandForChild);
    } else if (expandForChild) {
      this.expand();
    }
  }

  private hasMatchingAssignedNode(): boolean {
    const query = this.searchText.trim();
    return !!query && (this.usage.nodes ?? []).some(node => matchesName(query, node.displayName, node.name));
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
    this.expandSub?.unsubscribe();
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
    this.expandSub = this.toTree(this.usage).pipe(finalize(() => this.loading = false)).subscribe(tree => this.tree = tree);
  }

  /** Whether the collapsed root row matches the current search text. */
  get isRootHighlighted(): boolean {
    const query = this.searchText.trim();
    return !!query && matchesName(query, this.usage.displayName, this.usage.propertyTerm);
  }

  /** The keyword to highlight on the collapsed root row. */
  get rootHighlightKeyword(): string {
    if (!this.isRootHighlighted) {
      return '';
    }
    const q = this.searchText.trim();
    return isQuoted(q) ? q.slice(1, -1) : q;
  }

  /** Whether a node in the expanded tree matches the current search text (root or assigned node). */
  isHighlightedNode(node: BieFlatNode): boolean {
    const query = this.searchText.trim();
    if (!query) {
      return false;
    }
    if (node.level === 0) {
      return matchesName(query, node.displayName, node.name);
    }
    return this.assignmentsOf(node).length > 0 && matchesName(query, node.displayName, node.name);
  }

  /** The keyword to highlight on a node: the trimmed (and unquoted) search text for matching nodes, empty otherwise. */
  highlightKeywordFor(node: BieFlatNode): string {
    if (!this.isHighlightedNode(node)) {
      return '';
    }
    const q = this.searchText.trim();
    return isQuoted(q) ? q.slice(1, -1) : q;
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

    database.filters.add(new AssignedNodeFilter(assigned, () => this.searchText, () => this.hasMatchingAssignedNode()));
    database.filters.setActive(ASSIGNED_FILTER, true);

    // Expand what leads to an assigned node: the rows are what the filter lets stay, so each one that has children is on the way.
    for (let i = 0; i < dataSource.data.length; i++) {
      const node = dataSource.data[i];
      if (dataSource.isExpandable(node) && !dataSource.isExpanded(node)) {
        dataSource.expand(node);
      }
    }
    return { dataSource, assigned };
  }
}
