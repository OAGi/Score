import { TestBed } from '@angular/core/testing';
import { BranchSelectorComponent } from './branch-selector.component';

const release = (id: number, num: string) => ({ releaseId: id, releaseNum: num, state: 'Published', workingRelease: false });

describe('BranchSelectorComponent', () => {
  function create(all: ReturnType<typeof release>[], selected: ReturnType<typeof release>[]) {
    const fixture = TestBed.createComponent(BranchSelectorComponent<any>);
    fixture.componentRef.setInput('multiple', true);
    fixture.componentRef.setInput('releases', all);
    fixture.componentRef.setInput('selected', selected);
    return fixture.componentInstance;
  }

  afterEach(() => TestBed.resetTestingModule());

  it('has the select-all check box unchecked while none is chosen, dashed while some are, and checked when all are', () => {
    const a = release(1, '10.12');
    const b = release(2, '10.13.3');

    const none = create([a, b], []);
    expect([none.allSelected(), none.someSelected()]).toEqual([false, false]);
    TestBed.resetTestingModule();

    const some = create([a, b], [b]);
    expect([some.allSelected(), some.someSelected()]).toEqual([false, true]);
    TestBed.resetTestingModule();

    const all = create([a, b], [a, b]);
    expect([all.allSelected(), all.someSelected()]).toEqual([true, false]);
  });

  it('is checked when the only branch is chosen', () => {
    const only = release(2, '10.13.3');
    const component = create([only], [only]);
    expect([component.allSelected(), component.someSelected()]).toEqual([true, false]);
  });
});
