import { FormControl } from '@angular/forms';
import { ReplaySubject } from 'rxjs';
import { BusinessContextValueDialogComponent } from './business-context-value-dialog.component';

describe('BusinessContextValueDialogComponent', () => {
  const createScrollComponent = (wrapperOverrides: Partial<HTMLDivElement> = {}) => {
    const component = Object.create(BusinessContextValueDialogComponent.prototype) as BusinessContextValueDialogComponent;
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
    component.cardsWrapper = { nativeElement: wrapper } as any;
    return { component, wrapper };
  };

  it('should be defined', () => {
    expect(BusinessContextValueDialogComponent).toBeTruthy();
  });

  it('filters Context Scheme Values when a value has no Meaning', () => {
    const component: any = Object.create(BusinessContextValueDialogComponent.prototype);
    component.businessContextValue = { contextSchemeId: 's1' };
    component.contextSchemeValueList = [
      { contextSchemeId: 's1', value: 'A', meaning: null },
      { contextSchemeId: 's1', value: 'B', meaning: 'Beta' },
      { contextSchemeId: 's2', value: 'C', meaning: 'Gamma' }
    ];
    component.contextSchemeValueListFilterCtrl = new FormControl();
    component.filteredContextSchemeValueList = new ReplaySubject(1);
    let shown: any[] = [];
    component.filteredContextSchemeValueList.subscribe((list: any[]) => shown = list);

    component.resetCtxSchemeValues();
    expect(shown.map(e => e.value)).toEqual(['A', 'B']);

    component.contextSchemeValueListFilterCtrl.setValue('zzz');
    expect(() => component.filterCtxSchemeValues()).not.toThrow();
    expect(shown).toEqual([]);

    component.contextSchemeValueListFilterCtrl.setValue('bet');
    component.filterCtxSchemeValues();
    expect(shown.map(e => e.value)).toEqual(['B']);
  });

  it('enables right navigation only when cards overflow to the right', () => {
    const { component } = createScrollComponent({ scrollLeft: 0, scrollWidth: 1200, clientWidth: 400 });

    component.updateScrollState();

    expect(component.canScrollLeft).toBe(false);
    expect(component.canScrollRight).toBe(true);
  });

  it('enables both left and right navigation when scrolled to the middle card', () => {
    const { component } = createScrollComponent({ scrollLeft: 400, scrollWidth: 1200, clientWidth: 400 });

    component.updateScrollState();

    expect(component.canScrollLeft).toBe(true);
    expect(component.canScrollRight).toBe(true);
  });

  it('hides both navigation buttons when all cards fit within subpixel rounding tolerance', () => {
    const { component } = createScrollComponent({ scrollLeft: 0, scrollWidth: 902, clientWidth: 900 });

    component.updateScrollState();

    expect(component.canScrollLeft).toBe(false);
    expect(component.canScrollRight).toBe(false);
  });

  it('enables left navigation only at the far right card', () => {
    const { component } = createScrollComponent({ scrollLeft: 800, scrollWidth: 1200, clientWidth: 400 });

    component.updateScrollState();

    expect(component.canScrollLeft).toBe(true);
    expect(component.canScrollRight).toBe(false);
  });

  it('scrolls by one card width when navigating left or right', () => {
    const { component, wrapper } = createScrollComponent({
      querySelector: vi.fn((selector: string) =>
        selector === '.card-slide' ? ({ offsetWidth: 360 } as HTMLElement) : null),
    });

    component.scrollByCard(1);
    component.scrollByCard(-1);

    expect(wrapper.scrollBy).toHaveBeenNthCalledWith(1, { left: 360, behavior: 'smooth' });
    expect(wrapper.scrollBy).toHaveBeenNthCalledWith(2, { left: -360, behavior: 'smooth' });
  });
});
