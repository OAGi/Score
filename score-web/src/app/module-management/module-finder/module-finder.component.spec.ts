import { ModuleFinderComponent } from './module-finder.component';

describe('ModuleFinderComponent', () => {
  const createComponent = (wrapperOverrides: Partial<HTMLDivElement> = {}) => {
    const component = Object.create(ModuleFinderComponent.prototype) as ModuleFinderComponent;
    (component as any).cdr = { markForCheck: vi.fn() };
    component.canScrollLeft = false;
    component.canScrollRight = false;
    const wrapper = {
      scrollLeft: 0,
      scrollWidth: 600,
      clientWidth: 600,
      querySelector: vi.fn(() => null),
      scrollBy: vi.fn(),
      scrollTo: vi.fn(),
      ...wrapperOverrides,
    } as unknown as HTMLDivElement;
    component.finderWrapper = { nativeElement: wrapper } as any;
    return { component, wrapper };
  };

  it('enables right navigation only when content overflows to the right', () => {
    const { component } = createComponent({ scrollLeft: 0, scrollWidth: 1200, clientWidth: 600 });

    component.updateScrollState();

    expect(component.canScrollLeft).toBe(false);
    expect(component.canScrollRight).toBe(true);
  });

  it('enables both left and right navigation when scrolled to the middle', () => {
    const { component } = createComponent({ scrollLeft: 250, scrollWidth: 1200, clientWidth: 600 });

    component.updateScrollState();

    expect(component.canScrollLeft).toBe(true);
    expect(component.canScrollRight).toBe(true);
  });

  it('hides both navigation buttons when content fits within subpixel rounding tolerance', () => {
    const { component } = createComponent({ scrollLeft: 0, scrollWidth: 602, clientWidth: 600 });

    component.updateScrollState();

    expect(component.canScrollLeft).toBe(false);
    expect(component.canScrollRight).toBe(false);
  });

  it('enables left navigation only at the far right end', () => {
    const { component } = createComponent({ scrollLeft: 600, scrollWidth: 1200, clientWidth: 600 });

    component.updateScrollState();

    expect(component.canScrollLeft).toBe(true);
    expect(component.canScrollRight).toBe(false);
  });

  it('scrolls by one column width when navigating left or right', () => {
    const { component, wrapper } = createComponent({
      querySelector: vi.fn(() => ({ offsetWidth: 250 } as HTMLElement)),
    });

    component.scrollByColumn(1);
    component.scrollByColumn(-1);

    expect(wrapper.scrollBy).toHaveBeenNthCalledWith(1, { left: 250, behavior: 'smooth' });
    expect(wrapper.scrollBy).toHaveBeenNthCalledWith(2, { left: -250, behavior: 'smooth' });
  });
});
