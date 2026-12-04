import { CdkDragDrop, CdkDragMove, DragDropModule } from '@angular/cdk/drag-drop';
import { CdkVirtualScrollViewport, ScrollingModule } from '@angular/cdk/scrolling';
import { DataSource } from '@angular/cdk/collections';
import { NgTemplateOutlet } from '@angular/common';
import {
  ChangeDetectionStrategy,
  ChangeDetectorRef,
  Component,
  ContentChild,
  DestroyRef,
  EventEmitter,
  inject,
  Input,
  Output,
  QueryList,
  TemplateRef,
  ViewChild,
  ViewChildren,
  ViewEncapsulation
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Observable, Subscription } from 'rxjs';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule, MatMenuPanel, MatMenuTrigger } from '@angular/material/menu';
import { MatTooltipModule } from '@angular/material/tooltip';

/** What a tree row needs from a node. */
export interface TreeViewportNode {
  level: number;
  hashPath: string;
  path?: string;
  queryPath?: string;
  isCycle?: boolean;
  showCopyLinkIcon?: boolean;
}

export interface TreeViewportDataSource<N> extends DataSource<N> {
  isExpandable(node: N): boolean;

  isExpanded(node: N): boolean;

  toggle(node: N): void;
}

/** What the row keyboard navigation needs from a tree searcher (it owns the visible order of the nodes). */
export interface TreeViewportSearcher<N> {
  next(node: N): N;

  prev(node: N): N;

  /** The row of the node (expanding the tree down to it when needed). */
  getNodeIndex(node: N): number;

  /** Emits when what the rows show of the search (which nodes are matches) changes on its own: its end, its reset. */
  progress: Observable<void>;
}

export interface TreeViewportNodeKey<N> {
  node: N;
  event: KeyboardEvent;
}

/**
 * The node tree of a tree-detail screen: a virtual-scrolled list of rows, each with an expand toggle, a content
 * area, the copy-link / context-menu actions and, when enabled, drag-and-drop reordering.
 *
 * The row content comes from the template named `content` (context: the node); a template named `lead` renders
 * before the expand toggle (e.g. guide lines) and `prefix` between the toggle and the content (e.g. a checkbox). Use a derivative (`score-cc-tree-viewport`,
 * `score-bie-tree-viewport`) rather than this component directly.
 *
 * Keyboard (row focused): arrows move the cursor / expand / collapse, Enter selects, `o` opens the context menu;
 * any other key is emitted as `nodeKey` for the host to handle.
 */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  encapsulation: ViewEncapsulation.None,
  imports: [ScrollingModule, DragDropModule, NgTemplateOutlet, MatButtonModule, MatIconModule, MatMenuModule,
    MatTooltipModule],
  selector: 'score-tree-viewport',
  styleUrl: './tree-viewport.component.css',
  templateUrl: './tree-viewport.component.html'
})
export class TreeViewportComponent<N extends TreeViewportNode = TreeViewportNode> {

  @Input({ required: true }) dataSource: TreeViewportDataSource<N>;
  @Input() set searcher(searcher: TreeViewportSearcher<N>) {
    this._searcher = searcher;
    this.searchSubscription?.unsubscribe();
    // The rows show which nodes are matches; a search that ends or is cleared changes that without any event of the rows.
    this.searchSubscription = searcher?.progress
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.cdr.markForCheck());
  }

  get searcher(): TreeViewportSearcher<N> {
    return this._searcher;
  }
  @Input() cursorNode: N | undefined;
  @Input() height: number;
  /** The height of a row; keep it equal to the rows' `min-height` in tree-viewport.component.css. */
  @Input() itemSize = 36;
  @Input() paddingPixel = 12;
  @Input() contextMenu: MatMenuPanel;
  /** The context menu of a node, when it differs per node; a node without one has no context-menu action. */
  @Input() contextMenuFor: (node: N) => MatMenuPanel | null;
  @Input() showCopyLink = true;
  /** Arrow keys, Enter and `o` act on the cursor node; turn off for a tree that only reacts to clicks. */
  @Input() keyboardNavigation = true;
  /** Rows for which drag-and-drop is enabled; without it nothing is draggable. */
  @Input() isDraggable: (node: N) => boolean = () => false;
  @Input() showDragHandle: (node: N) => boolean = () => false;
  @Input() canDrop: () => boolean = () => true;
  /** The drop slot is highlighted as invalid while dragging. */
  @Input() dropInvalid = false;
  @Input() isDragHandleHidden: (node: N) => boolean = () => false;
  /** A click on the drag handle does not select the row. */
  @Input() dragHandleStopsClick = false;
  /** Rows whose copy-link / context-menu actions are hidden (e.g. while the row is being renamed). */
  @Input() isActionsHidden: (node: N) => boolean = () => false;

  @Output() cursorNodeChange = new EventEmitter<N>();
  @Output() nodeClick = new EventEmitter<N>();
  @Output() nodeKey = new EventEmitter<TreeViewportNodeKey<N>>();
  @Output() copyLink = new EventEmitter<N>();
  /** The context menu of a node is about to open. */
  @Output() contextMenuOpen = new EventEmitter<N>();
  @Output() dropped = new EventEmitter<CdkDragDrop<any>>();
  @Output() dragStarted = new EventEmitter<N>();
  @Output() dragMoved = new EventEmitter<CdkDragMove>();
  @Output() dragEnded = new EventEmitter<void>();

  @ContentChild('lead', { read: TemplateRef }) lead: TemplateRef<{ $implicit: N }>;
  @ContentChild('content', { read: TemplateRef }) content: TemplateRef<{ $implicit: N }>;
  @ContentChild('prefix', { read: TemplateRef }) prefix: TemplateRef<{ $implicit: N }>;

  private readonly cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  private _searcher: TreeViewportSearcher<N>;
  private searchSubscription: Subscription | undefined;

  @ViewChild(CdkVirtualScrollViewport, { static: true }) viewport: CdkVirtualScrollViewport;
  @ViewChildren(MatMenuTrigger) private menuTriggers: QueryList<MatMenuTrigger>;

  get minBufferPx(): number {
    return 10000 * this.itemSize;
  }

  get maxBufferPx(): number {
    return 1000000 * this.itemSize;
  }

  onClick(node: N, event: MouseEvent) {
    // Cancelling the click of a checkbox makes the browser revert its native state, which leaves the input
    // unchecked while MatCheckbox (and the model) are checked.
    if (!(event.target as Element | null)?.closest?.('mat-checkbox')) {
      event.preventDefault();
    }
    event.stopPropagation();
    this.nodeClick.emit(node);
  }

  toggle(node: N, event: MouseEvent) {
    event.preventDefault();
    event.stopPropagation();
    this.dataSource.toggle(node);
  }

  onCopyLink(node: N, event: MouseEvent) {
    event.preventDefault();
    event.stopPropagation();
    this.copyLink.emit(node);
  }

  onContextMenuOpen(node: N, event: MouseEvent) {
    event.stopPropagation();
    this.contextMenuOpen.emit(node);
  }

  menuOf(node: N): MatMenuPanel | null {
    return this.contextMenuFor ? this.contextMenuFor(node) : this.contextMenu;
  }

  onKeydown(node: N, event: KeyboardEvent) {
    if (!this.keyboardNavigation) {
      return;
    }

    const target = event.target as HTMLElement;
    if (target.tagName === 'INPUT' || target.tagName === 'TEXTAREA' || target.isContentEditable) {
      return;
    }

    if (event.key === 'ArrowDown') {
      this.moveCursor(this.searcher.next(this.cursorNode));
    } else if (event.key === 'ArrowUp') {
      this.moveCursor(this.searcher.prev(this.cursorNode));
    } else if (event.key === 'ArrowLeft' || event.key === 'ArrowRight') {
      this.dataSource.toggle(this.cursorNode);
    } else if (event.key === 'Enter') {
      this.nodeClick.emit(this.cursorNode);
    } else if (event.key === 'o' || event.key === 'O') {
      this.menuTriggers.filter(e => e.menuData?.menuId === 'contextMenu' && e.menuData.hashPath === node.hashPath)
        .forEach(trigger => {
          this.contextMenuOpen.emit(node);
          if (!trigger.menuOpen) {
            trigger.openMenu();
          }
        });
    } else {
      this.nodeKey.emit({ node, event });
      return;
    }
    event.preventDefault();
    event.stopPropagation();
  }

  private moveCursor(node: N) {
    this.cursorNode = node;
    this.cursorNodeChange.emit(node);
  }

  /** Scroll to the node, expanding the tree down to it, and put the cursor on it. */
  scrollToNode(node: N, delay?: number) {
    if (!this.searcher) {
      // A page that opens on a node asks for this while it loads, before the `searcher` binding is set: that is done
      // once the view has been checked.
      setTimeout(() => this.searcher && this.scrollToNode(node, delay));
      return;
    }
    this.scrollToIndex(this.searcher.getNodeIndex(node), { delay, smooth: true });
    this.cursorNode = node;
    this.cursorNodeChange.emit(node);
  }

  /**
   * Scroll so that the row at `index` is the first visible one (or as near as the end of the tree allows).
   *
   * The scroll always waits for at least the end of the current task, and then for the viewport to have the row: a
   * caller that has just expanded nodes to reveal the row has changed the row count, and the viewport only knows the
   * new content height, and has the row, after it has rendered them, which for heavy rows can take a while.
   *
   * The position comes from the row itself, not from `index * itemSize`: a row taller than `itemSize` (a row with
   * content that does not fit) would add its error up along the way, and at the 300th row the target would be far
   * below the screen.
   */
  scrollToIndex(index: number, options: { delay?: number, smooth?: boolean } = {}) {
    if (index < 0) {
      return;
    }

    const scroll = (retries = 60) => {
      const element: HTMLElement | undefined = this.viewport.elementRef?.nativeElement;
      const row = this.renderedRow(index);
      const inData = !this.viewport.getDataLength || this.viewport.getDataLength() > index;
      if (element && !row && inData && retries > 0 && this.viewport.getDataLength) {
        // the row is not rendered yet (or the content is not as tall as the row's position yet)
        setTimeout(() => scroll(retries - 1), 16);
        return;
      }
      const offset = row && element
        ? row.getBoundingClientRect().top - element.getBoundingClientRect().top + element.scrollTop
        : index * this.itemSize;
      this.viewport.scrollToOffset(offset, options.smooth ? 'smooth' : 'auto');
      this.viewport.checkViewportSize();
    };
    setTimeout(scroll, options.delay || 0);
  }

  /** The element of the row, when it is rendered. */
  private renderedRow(index: number): HTMLElement | undefined {
    const element: HTMLElement | undefined = this.viewport.elementRef?.nativeElement;
    const range = this.viewport.getRenderedRange?.();
    if (!element || !range || index < range.start || index >= range.end) {
      return undefined;
    }
    return element.querySelectorAll<HTMLElement>('.example-item')[index - range.start];
  }
}
