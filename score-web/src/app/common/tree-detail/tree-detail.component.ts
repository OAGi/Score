import {
  ChangeDetectionStrategy,
  ChangeDetectorRef,
  Component,
  ElementRef,
  EventEmitter,
  HostBinding,
  HostListener,
  inject,
  Input,
  OnDestroy,
  Output,
  ViewChild,
  ViewEncapsulation
} from '@angular/core';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { AngularSplitModule } from 'angular-split';
import { Subscription } from 'rxjs';
import { TreeScrollTarget, TreeSearcher, TreeSearchBarComponent } from '../tree-search-bar/tree-search-bar.component';
import { TreeBreadcrumbNode, TreeBreadcrumbsComponent } from '../tree-breadcrumbs/tree-breadcrumbs.component';

/** Below this width (px) the detail pane becomes a slide-up bottom sheet over the tree. */
const NARROW_WIDTH = 768;
/** Height (px) of the header (search row + breadcrumbs) when it fits on one line; `heightOffset` already counts it. */
const BASE_HEADER_HEIGHT = 83;
/** Visible height (px) of the collapsed detail bottom sheet bar on narrow screens. */
const SHEET_PEEK_HEIGHT = 52;
/** Minimum vertical pointer travel (px) before a touch/drag on the sheet header becomes a drag gesture. */
const DRAG_THRESHOLD_PX = 6;
/** Minimum drag distance (px) to snap the sheet to the opposite state on release. */
const DRAG_SNAP_MIN_PX = 60;

export interface TreeDetailNode extends TreeBreadcrumbNode {
  parents?: TreeBreadcrumbNode[];
}

/**
 * Common layout of the tree-based detail screens (ACC, ASCCP, BCCP, BDT, Extension, BIE edit):
 * a sticky header (tree search, actions, breadcrumbs) above a resizable split of the node tree and the node detail.
 * On narrow (mobile) viewports the tree fills the screen and the detail pane becomes a slide-up bottom sheet:
 * selecting a node in the tree slides the detail sheet up for comfortable scrolling, and tapping the visible tree area
 * (or dragging/tapping the sheet header) slides it back down.
 *
 * Content slots: `[treeDetailSettings]` (settings gear button, stays on the right of the header even on narrow viewports),
 * `[treeDetailActions]` (action buttons: header on wide viewports; pinned bottom action bar on narrow viewports),
 * `[treeDetailTree]` (tree viewport and its menus), `[treeDetailPane]` (detail panels of the selected node).
 * The tree viewport should be sized with the component's `treeHeight` (e.g. `[style.height.px]="treeDetail.treeHeight"`).
 *
 * The operations every such screen needs on its tree are done here, not by the screen: searching, stepping through the
 * matches (which selects each one) and a click on a breadcrumb all bring the node into view in `tree`. A screen gives
 * the tree viewport as `[tree]` and reacts to `(nodeSelect)`.
 */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  encapsulation: ViewEncapsulation.None,
  imports: [MatCardModule, MatIconModule, AngularSplitModule, TreeSearchBarComponent, TreeBreadcrumbsComponent],
  selector: 'score-tree-detail',
  styleUrl: './tree-detail.component.css',
  templateUrl: './tree-detail.component.html'
})
export class TreeDetailComponent<N extends TreeDetailNode = TreeDetailNode> implements OnDestroy {

  private readonly cdr = inject(ChangeDetectorRef);

  /** Show the header once the tree and its searcher are ready. */
  @Input() ready = true;
  @Input() searcher: TreeSearcher<N> | undefined;

  private _tree: TreeScrollTarget<N> | undefined;
  private treeClickSubscription?: Subscription;

  /** The tree viewport (`score-cc-tree-viewport` etc.): where searches and breadcrumb clicks scroll to. */
  @Input() set tree(value: TreeScrollTarget<N> | undefined) {
    if (this._tree === value) {
      return;
    }
    this._tree = value;
    this.treeClickSubscription?.unsubscribe();
    this.treeClickSubscription = value?.nodeClick?.subscribe(node => this.onTreeNodeClick(node));
  }

  get tree(): TreeScrollTarget<N> | undefined {
    return this._tree;
  }

  @Input() selectedNode: N | undefined | null;
  /** Space (px) taken by everything but the tree viewport. */
  @Input() heightOffset = 180;
  /** Let the split scroll vertically (BIE edit). */
  @Input() splitScroll = false;

  /** A match was stepped to with the search arrows; the screen selects it. */
  @Output() nodeSelect = new EventEmitter<N>();

  /** Whether the mobile detail bottom sheet is currently expanded. */
  detailExpanded = false;
  /** True while the user is actively dragging the bottom sheet header. */
  isDragging = false;
  /** Inline translateY transform applied while dragging the bottom sheet. */
  sheetDragTransform: string | null = null;

  private viewportHeight = window.innerHeight;
  private viewportWidth = window.innerWidth;
  private headerHeight = BASE_HEADER_HEIGHT;
  private headerObserver?: ResizeObserver;
  private actionsBarHeight = 0;
  private actionsBarObserver?: ResizeObserver;
  private actionsBarRef?: ElementRef<HTMLElement>;
  private lastExpandedNode: N | undefined | null;

  private dragStartY = 0;
  private dragBaseOffset = 0;
  private dragMaxOffset = 0;
  private dragDeltaY = 0;
  private activePointerId: number | null = null;
  private suppressHeaderClick = false;
  private readonly boundPointerMove = (e: PointerEvent) => this.onSheetPointerMove(e);
  private readonly boundPointerUp = (e: PointerEvent) => this.onSheetPointerUp(e);

  @ViewChild('detailSheet', { read: ElementRef }) private detailSheet?: ElementRef<HTMLElement>;
  @ViewChild('sheetBody', { read: ElementRef }) private sheetBody?: ElementRef<HTMLElement>;

  /** On narrow viewports `[treeDetailActions]` is pinned to the bottom; its height lifts the sheet and snackbar above it. */
  @ViewChild('actionsBar', { read: ElementRef }) set actionsBar(ref: ElementRef<HTMLElement> | undefined) {
    this.actionsBarObserver?.disconnect();
    this.actionsBarRef = ref;
    this.syncActionsBarHeight();
    if (!ref || typeof ResizeObserver === 'undefined') {
      return;
    }
    this.actionsBarObserver = new ResizeObserver(() => {
      if (this.syncActionsBarHeight()) {
        this.cdr.detectChanges();
      }
    });
    this.actionsBarObserver.observe(ref.nativeElement);
  }

  /** The header wraps onto more lines on a small screen; its real height keeps the tree from overflowing the page. */
  @ViewChild('header', { read: ElementRef }) set header(ref: ElementRef<HTMLElement> | undefined) {
    this.headerObserver?.disconnect();
    if (!ref || typeof ResizeObserver === 'undefined') {
      return;
    }
    this.headerObserver = new ResizeObserver(() => {
      const height = ref.nativeElement.offsetHeight;
      if (height !== this.headerHeight) {
        this.headerHeight = height;
        this.cdr.detectChanges();
      }
    });
    this.headerObserver.observe(ref.nativeElement);
  }

  @HostBinding('class.narrow') get narrow(): boolean {
    return this.viewportWidth < NARROW_WIDTH;
  }

  get selectedNodeLabel(): string {
    return this.selectedNode?.displayName || this.selectedNode?.name || 'Details';
  }

  @HostListener('window:resize')
  onResize() {
    this.viewportHeight = window.innerHeight;
    this.viewportWidth = window.innerWidth;
    if (!this.narrow) {
      this.cancelDrag();
      this.detailExpanded = false;
    }
    this.syncActionsBarHeight();
  }

  @HostListener('document:keydown.escape')
  onEscape() {
    if (this.narrow && this.detailExpanded && !document.querySelector('.cdk-overlay-pane')) {
      this.collapseDetail();
    }
  }

  ngOnDestroy() {
    this.headerObserver?.disconnect();
    this.actionsBarObserver?.disconnect();
    this.clearActionsBarHeightVar();
    this.treeClickSubscription?.unsubscribe();
    this.cancelDrag();
  }

  onBreadcrumbClick(node: TreeBreadcrumbNode) {
    if (this.narrow && this.detailExpanded) {
      this.collapseDetail();
    }
    this.tree?.scrollToNode(node as N);
  }

  expandDetail(node?: N) {
    if (!this.narrow) {
      return;
    }
    const targetNode = node ?? this.selectedNode;
    if (targetNode !== this.lastExpandedNode && this.sheetBody?.nativeElement) {
      this.sheetBody.nativeElement.scrollTop = 0;
    }
    this.lastExpandedNode = targetNode;
    this.detailExpanded = true;
    this.cdr.markForCheck();
  }

  collapseDetail() {
    if (!this.detailExpanded) {
      return;
    }
    this.detailExpanded = false;
    this.cdr.markForCheck();
  }

  toggleDetail() {
    if (this.detailExpanded) {
      this.collapseDetail();
    } else {
      this.expandDetail();
    }
  }

  onSheetHeaderClick() {
    if (this.suppressHeaderClick) {
      this.suppressHeaderClick = false;
      return;
    }
    this.toggleDetail();
  }

  onSheetPointerDown(event: PointerEvent) {
    if (!this.narrow || event.button !== 0) {
      return;
    }
    const sheetEl = this.detailSheet?.nativeElement;
    if (!sheetEl) {
      return;
    }
    const maxOffset = Math.max(0, sheetEl.offsetHeight - SHEET_PEEK_HEIGHT);
    if (maxOffset <= 0) {
      return;
    }
    this.activePointerId = event.pointerId;
    this.dragStartY = event.clientY;
    this.dragDeltaY = 0;
    this.dragMaxOffset = maxOffset;
    this.dragBaseOffset = this.detailExpanded ? 0 : maxOffset;
    this.isDragging = false;
    window.addEventListener('pointermove', this.boundPointerMove);
    window.addEventListener('pointerup', this.boundPointerUp);
    window.addEventListener('pointercancel', this.boundPointerUp);
  }

  private onSheetPointerMove(event: PointerEvent) {
    if (event.pointerId !== this.activePointerId) {
      return;
    }
    const deltaY = event.clientY - this.dragStartY;
    if (!this.isDragging) {
      if (Math.abs(deltaY) < DRAG_THRESHOLD_PX) {
        return;
      }
      this.isDragging = true;
    }
    this.dragDeltaY = deltaY;
    const offset = Math.max(0, Math.min(this.dragMaxOffset, this.dragBaseOffset + deltaY));
    this.sheetDragTransform = `translateY(${offset}px)`;
    this.cdr.markForCheck();
  }

  private onSheetPointerUp(event: PointerEvent) {
    if (event.pointerId !== this.activePointerId) {
      return;
    }
    const wasDragging = this.isDragging;
    const deltaY = this.dragDeltaY;
    const snapThreshold = Math.min(DRAG_SNAP_MIN_PX, this.dragMaxOffset * 0.25);
    this.cancelDrag();

    if (wasDragging) {
      this.suppressHeaderClick = true;
      setTimeout(() => {
        this.suppressHeaderClick = false;
      }, 0);
      if (this.detailExpanded && deltaY > snapThreshold) {
        this.collapseDetail();
      } else if (!this.detailExpanded && deltaY < -snapThreshold) {
        this.expandDetail();
      }
    }
  }

  private cancelDrag() {
    this.activePointerId = null;
    this.isDragging = false;
    this.sheetDragTransform = null;
    window.removeEventListener('pointermove', this.boundPointerMove);
    window.removeEventListener('pointerup', this.boundPointerUp);
    window.removeEventListener('pointercancel', this.boundPointerUp);
  }

  private onTreeNodeClick(node: N) {
    if (this.narrow) {
      this.expandDetail(node);
    }
  }

  private syncActionsBarHeight(): boolean {
    const height = this.narrow ? (this.actionsBarRef?.nativeElement.offsetHeight ?? 0) : 0;
    if (typeof document !== 'undefined') {
      if (height > 0) {
        document.documentElement.style.setProperty('--tree-detail-actions-height', `${height}px`);
      } else {
        this.clearActionsBarHeightVar();
      }
    }
    if (height !== this.actionsBarHeight) {
      this.actionsBarHeight = height;
      return true;
    }
    return false;
  }

  private clearActionsBarHeightVar() {
    if (typeof document !== 'undefined') {
      document.documentElement.style.removeProperty('--tree-detail-actions-height');
    }
  }

  get treeHeight(): number {
    const base = this.viewportHeight - this.heightOffset - Math.max(0, this.headerHeight - BASE_HEADER_HEIGHT);
    if (this.narrow) {
      return Math.max(280, base - SHEET_PEEK_HEIGHT - this.actionsBarHeight);
    }
    return base;
  }
}
