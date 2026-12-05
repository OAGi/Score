import { TestBed } from '@angular/core/testing';
import { BusinessContextSelectorComponent } from './business-context-selector.component';

const ctx = (id: number, name: string) => ({ businessContextId: id, guid: 'g' + id, name });

describe('BusinessContextSelectorComponent', () => {
  function create(all: ReturnType<typeof ctx>[], selected: ReturnType<typeof ctx>[]) {
    const fixture = TestBed.createComponent(BusinessContextSelectorComponent);
    fixture.componentRef.setInput('businessContexts', all);
    fixture.componentRef.setInput('selected', selected);
    return fixture.componentInstance;
  }

  afterEach(() => TestBed.resetTestingModule());

  it('has the select-all check box unchecked while none is chosen, dashed while some are, and checked when all are', () => {
    const a = ctx(1, 'A');
    const b = ctx(2, 'B');

    const none = create([a, b], []);
    expect([none.allSelected(), none.someSelected()]).toEqual([false, false]);
    TestBed.resetTestingModule();

    const some = create([a, b], [a]);
    expect([some.allSelected(), some.someSelected()]).toEqual([false, true]);
    TestBed.resetTestingModule();

    const all = create([a, b], [a, b]);
    expect([all.allSelected(), all.someSelected()]).toEqual([true, false]);
  });

  it('is not all selected when there is nothing to choose, and selects or unselects all of them', () => {
    expect(create([], []).allSelected()).toBe(false);
    TestBed.resetTestingModule();

    const component = create([ctx(1, 'A'), ctx(2, 'B')], []);
    const emitted: unknown[][] = [];
    component.selectedChange.subscribe(v => emitted.push(v));
    component.toggleAll(true);
    component.toggleAll(false);
    expect(emitted).toEqual([[ctx(1, 'A'), ctx(2, 'B')], []]);
  });

  it('is as wide as its longest name needs, between 10 and 18rem, unless a width is given', () => {
    const short = create([ctx(1, 'EU')], []);
    expect(short.fittingWidth()).toBe('10rem');
    TestBed.resetTestingModule();

    const some = create([ctx(1, 'Test'), ctx(2, 'Energy and Utilities')], []);
    expect(some.fittingWidth()).toBe((7 + 20 * 0.43) + 'rem');
    TestBed.resetTestingModule();

    const long = create([ctx(1, 'x'.repeat(100))], []);
    expect(long.fittingWidth()).toBe('18rem');
    TestBed.resetTestingModule();

    const fixed = create([ctx(1, 'EU')], []);
    TestBed.createComponent(BusinessContextSelectorComponent); // a second one must not share the width
    expect(fixed.fittingWidth()).toBe('10rem');
    TestBed.resetTestingModule();

    const fixture = TestBed.createComponent(BusinessContextSelectorComponent);
    fixture.componentRef.setInput('businessContexts', [ctx(1, 'EU')]);
    fixture.componentRef.setInput('width', '100%');
    expect(fixture.componentInstance.fittingWidth()).toBe('100%');
  });
});
