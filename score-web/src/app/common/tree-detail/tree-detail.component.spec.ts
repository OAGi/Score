import { ChangeDetectionStrategy, Component, ViewChild } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { Subject } from 'rxjs';
import { TreeDetailComponent, TreeDetailNode } from './tree-detail.component';
import { TreeScrollTarget, TreeSearcher } from '../tree-search-bar/tree-search-bar.component';

interface TestNode extends TreeDetailNode {
  id: string;
}

class StubTree implements TreeScrollTarget<TestNode> {
  nodeClick = new Subject<TestNode>();
  scrolledNodes: TestNode[] = [];

  scrollToIndex(): void {}

  scrollToNode(node: TestNode): void {
    this.scrolledNodes.push(node);
  }
}

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [TreeDetailComponent],
  template: `
    <score-tree-detail [ready]="ready" [searcher]="searcher" [tree]="tree" [selectedNode]="selectedNode" [heightOffset]="180">
      <button treeDetailSettings type="button" class="stub-settings">Settings</button>
      <div treeDetailActions class="actions">
        <button type="button" class="stub-action" (click)="actionClicks = actionClicks + 1">Update</button>
      </div>
      <div treeDetailTree class="stub-tree">Tree</div>
      <div treeDetailPane class="stub-detail">Detail</div>
    </score-tree-detail>`
})
class HostComponent {
  @ViewChild(TreeDetailComponent, { static: true }) treeDetail!: TreeDetailComponent<TestNode>;
  ready = false;
  searcher: TreeSearcher<TestNode> | undefined = undefined;
  tree = new StubTree();
  selectedNode: TestNode | null = { id: '1', name: 'Invoice', displayName: 'Invoice Header' };
  actionClicks = 0;
}

describe('TreeDetailComponent', () => {
  let fixture: ComponentFixture<HostComponent>;
  let host: HostComponent;
  const originalInnerWidth = window.innerWidth;
  const originalInnerHeight = window.innerHeight;

  const setViewport = (width: number, height: number): void => {
    Object.defineProperty(window, 'innerWidth', { configurable: true, value: width });
    Object.defineProperty(window, 'innerHeight', { configurable: true, value: height });
    window.dispatchEvent(new Event('resize'));
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
  };

  const el = (selector: string): HTMLElement | null => fixture.nativeElement.querySelector(selector);

  beforeEach(() => {
    Object.defineProperty(window, 'innerWidth', { configurable: true, value: 1280 });
    Object.defineProperty(window, 'innerHeight', { configurable: true, value: 900 });
    TestBed.configureTestingModule({ imports: [NoopAnimationsModule] });
    fixture = TestBed.createComponent(HostComponent);
    host = fixture.componentInstance;
    fixture.detectChanges();
  });

  afterEach(() => {
    Object.defineProperty(window, 'innerWidth', { configurable: true, value: originalInnerWidth });
    Object.defineProperty(window, 'innerHeight', { configurable: true, value: originalInnerHeight });
  });

  it('keeps the side-by-side split on wide viewports without rendering the mobile sheet header', () => {
    expect(host.treeDetail.narrow).toBe(false);
    expect(el('.tree-detail-sheet-header')).toBeNull();
    expect(el('.tree-detail-sheet-backdrop')).toBeNull();
    expect(host.treeDetail.treeHeight).toBe(900 - 180);

    // Clicking a node on desktop does not activate the mobile sheet.
    host.tree.nodeClick.next({ id: '2', name: 'Line' });
    fixture.detectChanges();
    expect(host.treeDetail.detailExpanded).toBe(false);
  });

  it('shows the full-height tree with a collapsed bottom sheet by default on narrow viewports', () => {
    setViewport(390, 844);

    expect(host.treeDetail.narrow).toBe(true);
    expect(host.treeDetail.detailExpanded).toBe(false);
    // Full viewport height minus heightOffset (180) and collapsed peek bar (52).
    expect(host.treeDetail.treeHeight).toBe(844 - 180 - 52);

    const header = el('.tree-detail-sheet-header')!;
    expect(header).toBeTruthy();
    expect(header.getAttribute('aria-expanded')).toBe('false');
    expect(el('.tree-detail-sheet-title')?.textContent?.trim()).toBe('Invoice Header');
    expect(el('.tree-detail-sheet-backdrop')).toBeNull();
    expect(el('as-split-area.right-panel')?.classList.contains('detail-sheet-expanded')).toBe(false);
  });

  it('slides the detail sheet up when a tree node is clicked on narrow viewports, and collapses when the tree backdrop is clicked', () => {
    setViewport(390, 844);

    const child: TestNode = { id: '2', name: 'Amount' };
    host.selectedNode = child;
    host.tree.nodeClick.next(child);
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();

    expect(host.treeDetail.detailExpanded).toBe(true);
    expect(el('as-split-area.right-panel')?.classList.contains('detail-sheet-expanded')).toBe(true);
    expect(el('.tree-detail-sheet-title')?.textContent?.trim()).toBe('Amount');

    const backdrop = el('.tree-detail-sheet-backdrop')!;
    expect(backdrop).toBeTruthy();
    backdrop.click();
    fixture.detectChanges();

    expect(host.treeDetail.detailExpanded).toBe(false);
    expect(el('.tree-detail-sheet-backdrop')).toBeNull();
    expect(el('as-split-area.right-panel')?.classList.contains('detail-sheet-expanded')).toBe(false);
  });

  it('toggles the detail sheet when tapping the sheet header and collapses on Escape or breadcrumb click', () => {
    setViewport(390, 844);

    const header = el('.tree-detail-sheet-header')!;
    header.click();
    fixture.detectChanges();
    expect(host.treeDetail.detailExpanded).toBe(true);

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    fixture.detectChanges();
    expect(host.treeDetail.detailExpanded).toBe(false);

    header.click();
    fixture.detectChanges();
    expect(host.treeDetail.detailExpanded).toBe(true);

    const root: TestNode = { id: '1', name: 'Invoice' };
    host.treeDetail.onBreadcrumbClick(root);
    fixture.detectChanges();
    expect(host.treeDetail.detailExpanded).toBe(false);
    expect(host.tree.scrolledNodes).toEqual([root]);
  });

  it('resets the expanded sheet state when resizing from narrow back to wide', () => {
    setViewport(390, 844);
    host.tree.nodeClick.next({ id: '1', name: 'Invoice' });
    fixture.detectChanges();
    expect(host.treeDetail.detailExpanded).toBe(true);

    setViewport(1280, 900);
    expect(host.treeDetail.narrow).toBe(false);
    expect(host.treeDetail.detailExpanded).toBe(false);
    expect(el('.tree-detail-sheet-header')).toBeNull();
  });

  it('falls back to "Details" in the sheet header when no node is selected', () => {
    host.selectedNode = null;
    setViewport(390, 844);

    expect(el('.tree-detail-sheet-title')?.textContent?.trim()).toBe('Details');
  });

  it('syncs --tree-detail-actions-height on narrow viewports and clears it when returning to wide', () => {
    host.ready = true;
    host.searcher = {
      inputKeyword: '',
      searchKeyword: '',
      resultCount: 0,
      searchedUnit: '',
      searchIndex: 0,
      searchedItemCount: 0,
      fullSearched: false,
      isSearching: false,
      progress: new Subject<void>(),
      resetSearch: () => {},
      search: () => new Subject<number>(),
      go: () => new Subject<number>(),
      nodeAt: () => ({ id: '1', name: 'Invoice' }),
    };
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();

    const settingsSlot = el('.tree-detail-settings .stub-settings');
    expect(settingsSlot).toBeTruthy();

    const actionsBar = el('.tree-detail-actions')!;
    expect(actionsBar).toBeTruthy();
    expect(actionsBar.querySelector('.stub-settings')).toBeNull();
    Object.defineProperty(actionsBar, 'offsetHeight', { configurable: true, value: 56 });

    setViewport(390, 844);
    expect(document.documentElement.style.getPropertyValue('--tree-detail-actions-height')).toBe('56px');
    expect(host.treeDetail.treeHeight).toBe(844 - 180 - 52 - 56);

    setViewport(1280, 900);
    expect(document.documentElement.style.getPropertyValue('--tree-detail-actions-height')).toBe('');
    expect(host.treeDetail.treeHeight).toBe(900 - 180);
  });
});
