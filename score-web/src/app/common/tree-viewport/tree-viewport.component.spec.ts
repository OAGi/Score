import { Subject } from 'rxjs';
import { TreeViewportComponent } from './tree-viewport.component';

describe('TreeViewportComponent', () => {

  const key = (name: string, target: Partial<HTMLElement> = { tagName: 'DIV' }) => ({
    key: name, target, preventDefault: vi.fn(), stopPropagation: vi.fn()
  } as any);

  let ctx: any;

  beforeEach(() => {
    ctx = {
      keyboardNavigation: true,
      cursorNode: { id: 'cursor' },
      cursorNodeChange: { emit: vi.fn() },
      nodeClick: { emit: vi.fn() },
      nodeKey: { emit: vi.fn() },
      dataSource: { toggle: vi.fn() },
      searcher: { next: vi.fn(() => ({ id: 'next' })), prev: vi.fn(() => ({ id: 'prev' })) },
      moveCursor(node: any) {
        this.cursorNode = node;
        this.cursorNodeChange.emit(node);
      }
    };
  });

  it('moves the cursor with the arrow keys', () => {
    const down = key('ArrowDown');
    TreeViewportComponent.prototype.onKeydown.call(ctx, {} as any, down);
    expect(ctx.cursorNodeChange.emit).toHaveBeenCalledWith({ id: 'next' });
    expect(down.preventDefault).toHaveBeenCalled();

    TreeViewportComponent.prototype.onKeydown.call(ctx, {} as any, key('ArrowUp'));
    expect(ctx.cursorNodeChange.emit).toHaveBeenCalledWith({ id: 'prev' });
  });

  it('toggles the cursor node with left/right and selects it with Enter', () => {
    TreeViewportComponent.prototype.onKeydown.call(ctx, {} as any, key('ArrowRight'));
    expect(ctx.dataSource.toggle).toHaveBeenCalledWith({ id: 'cursor' });

    TreeViewportComponent.prototype.onKeydown.call(ctx, {} as any, key('Enter'));
    expect(ctx.nodeClick.emit).toHaveBeenCalledWith({ id: 'cursor' });
  });

  it('hands other keys to the host and leaves them unhandled', () => {
    const node: any = { hashPath: 'a' };
    const space = key(' ');
    TreeViewportComponent.prototype.onKeydown.call(ctx, node, space);
    expect(ctx.nodeKey.emit).toHaveBeenCalledWith({ node, event: space });
    expect(space.preventDefault).not.toHaveBeenCalled();
  });

  it('does nothing on key presses when keyboard navigation is off', () => {
    ctx.keyboardNavigation = false;
    TreeViewportComponent.prototype.onKeydown.call(ctx, {} as any, key('ArrowDown'));
    expect(ctx.searcher.next).not.toHaveBeenCalled();
    expect(ctx.nodeKey.emit).not.toHaveBeenCalled();
  });

  it('uses the per-node context menu when one is given', () => {
    const own: any = {};
    const shared: any = {};
    expect(TreeViewportComponent.prototype.menuOf.call({ contextMenu: shared }, {} as any)).toBe(shared);
    expect(TreeViewportComponent.prototype.menuOf.call({ contextMenu: shared, contextMenuFor: () => own }, {} as any)).toBe(own);
  });

  it('ignores keys typed into an input', () => {
    TreeViewportComponent.prototype.onKeydown.call(ctx, {} as any, key('ArrowDown', { tagName: 'INPUT' }));
    expect(ctx.searcher.next).not.toHaveBeenCalled();
    expect(ctx.nodeKey.emit).not.toHaveBeenCalled();
  });

  it('scrolls to the row offset, after the delay when given', () => {
    vi.useFakeTimers();
    try {
      const viewport = { scrollToOffset: vi.fn(), checkViewportSize: vi.fn() };
      const self = { viewport, itemSize: 33, renderedRow: () => undefined } as any;

      TreeViewportComponent.prototype.scrollToIndex.call(self, 2, { delay: 100, smooth: true });
      expect(viewport.scrollToOffset).not.toHaveBeenCalled();
      vi.advanceTimersByTime(100);
      expect(viewport.scrollToOffset).toHaveBeenCalledWith(66, 'smooth');

      // without a delay it still waits for the viewport to render rows that were just revealed
      TreeViewportComponent.prototype.scrollToIndex.call(self, 4);
      expect(viewport.scrollToOffset).toHaveBeenCalledTimes(1);
      vi.advanceTimersByTime(0);
      expect(viewport.scrollToOffset).toHaveBeenLastCalledWith(132, 'auto');

      TreeViewportComponent.prototype.scrollToIndex.call(self, -1);
      vi.advanceTimersByTime(1000);
      expect(viewport.scrollToOffset).toHaveBeenCalledTimes(2);
    } finally {
      vi.useRealTimers();
    }
  });

  it('scrolls to a node smoothly and puts the cursor on it', () => {
    const self: any = {
      searcher: { getNodeIndex: vi.fn().mockReturnValue(7) },
      scrollToIndex: vi.fn(),
      cursorNodeChange: { emit: vi.fn() }
    };
    const node = { name: 'n' };

    TreeViewportComponent.prototype.scrollToNode.call(self, node, 500);

    expect(self.searcher.getNodeIndex).toHaveBeenCalledWith(node);
    expect(self.scrollToIndex).toHaveBeenCalledWith(7, { delay: 500, smooth: true });
    expect(self.cursorNode).toBe(node);
    expect(self.cursorNodeChange.emit).toHaveBeenCalledWith(node);
  });

  it('scrolls to where the row really is when rows are not as tall as itemSize', () => {
    vi.useFakeTimers();
    try {
      const element = { getBoundingClientRect: () => ({ top: 100 }), scrollTop: 1000 };
      const viewport = {
        scrollToOffset: vi.fn(), checkViewportSize: vi.fn(), elementRef: { nativeElement: element },
        getDataLength: () => 400
      };
      const row = { getBoundingClientRect: () => ({ top: 500 }) };
      const self = { viewport, itemSize: 33, renderedRow: () => row } as any;

      TreeViewportComponent.prototype.scrollToIndex.call(self, 300, { smooth: true });
      vi.advanceTimersByTime(0);

      // 500 - 100 below the viewport's top edge, on top of what is scrolled already (not 300 * 33)
      expect(viewport.scrollToOffset).toHaveBeenCalledWith(1400, 'smooth');
    } finally {
      vi.useRealTimers();
    }
  });

  it('waits until the row is rendered before it scrolls to it', () => {
    vi.useFakeTimers();
    try {
      const rendered: { row?: any } = {};
      const viewport = {
        scrollToOffset: vi.fn(), checkViewportSize: vi.fn(),
        elementRef: { nativeElement: { getBoundingClientRect: () => ({ top: 0 }), scrollTop: 0 } },
        getDataLength: () => 400
      };
      const self = { viewport, itemSize: 33, renderedRow: () => rendered.row } as any;

      TreeViewportComponent.prototype.scrollToIndex.call(self, 5);
      vi.advanceTimersByTime(100);
      expect(viewport.scrollToOffset).not.toHaveBeenCalled();

      rendered.row = { getBoundingClientRect: () => ({ top: 180 }) };
      vi.advanceTimersByTime(50);
      expect(viewport.scrollToOffset).toHaveBeenCalledWith(180, 'auto');
    } finally {
      vi.useRealTimers();
    }
  });

  it('refreshes its rows when the search it shows changes (its end, its reset)', () => {
    const progress = new Subject<void>();
    const self: any = { cdr: { markForCheck: vi.fn() }, destroyRef: { onDestroy: () => () => undefined } };
    const setSearcher = Object.getOwnPropertyDescriptor(TreeViewportComponent.prototype, 'searcher')!.set!;

    setSearcher.call(self, { progress });
    progress.next();

    expect(self.cdr.markForCheck).toHaveBeenCalledTimes(1);
  });

  describe('onClick', () => {
    const click = (closest: (selector: string) => unknown) => ({
      target: { closest }, preventDefault: vi.fn(), stopPropagation: vi.fn()
    } as any);

    it('selects the node and cancels the click of a plain row', () => {
      const event = click(() => null);
      TreeViewportComponent.prototype.onClick.call(ctx, { id: 'n' } as any, event);

      expect(event.preventDefault).toHaveBeenCalled();
      expect(event.stopPropagation).toHaveBeenCalled();
      expect(ctx.nodeClick.emit).toHaveBeenCalledWith({ id: 'n' });
    });

    it('does not cancel the click of a checkbox, or the browser reverts the native input state', () => {
      const event = click(selector => (selector === 'mat-checkbox' ? {} : null));
      TreeViewportComponent.prototype.onClick.call(ctx, { id: 'n' } as any, event);

      expect(event.preventDefault).not.toHaveBeenCalled();
      expect(event.stopPropagation).toHaveBeenCalled();
      expect(ctx.nodeClick.emit).toHaveBeenCalledWith({ id: 'n' });
    });
  });
});

describe('TreeViewportComponent.scrollToNode before the searcher is bound', () => {
  afterEach(() => vi.useRealTimers());

  it('waits for the binding instead of failing, then scrolls to the node', () => {
    vi.useFakeTimers();
    const node = { id: 'target' };
    const component = Object.create(TreeViewportComponent.prototype) as any;
    Object.defineProperty(component, 'searcher', { value: undefined, writable: true });
    component.scrollToIndex = vi.fn();
    component.cursorNodeChange = { emit: vi.fn() };

    component.scrollToNode(node, 500);
    component.searcher = { getNodeIndex: () => 4 };
    vi.runAllTimers();

    expect(component.scrollToIndex).toHaveBeenCalledWith(4, { delay: 500, smooth: true });
    expect(component.cursorNodeChange.emit).toHaveBeenCalledWith(node);
  });
});
