import { signal } from '@angular/core';
import { vi } from 'vitest';
import { AgencyIdListListComponent } from '../agency-id-list-management/agency-id-list-list/agency-id-list-list.component';
import { CcListComponent } from '../cc-management/cc-list/cc-list.component';
import { DtListComponent } from '../cc-management/dt-list/dt-list.component';
import { CodeListListComponent } from '../code-list-management/code-list-list/code-list-list.component';

/**
 * The Working branch and a release offer different states. A selected state that the new branch does not offer
 * is dropped from the query, since the State field would not show it.
 */
describe.each([
  ['CodeListListComponent', CodeListListComponent],
  ['AgencyIdListListComponent', AgencyIdListListComponent],
  ['CcListComponent', CcListComponent],
  ['DtListComponent', DtListComponent],
])('%s.onBranchChange', (_name, componentType) => {

  function changeBranch(workingRelease: boolean, states: string[]): unknown {
    const values: Record<string, unknown> = { states };
    let searched: unknown;
    const component: any = Object.create(componentType.prototype);
    const releaseChoice: any = { choose: vi.fn((release: any) => releaseChoice.release = release) };
    Object.assign(component, {
      view: () => ({
        setFilter: (key: string, value: unknown) => values[key] = value,
        filterValue: (key: string) => values[key],
        onSearch: () => searched = values['states'],
      }),
      releaseChoice,
      libraryChoice: { library: { libraryId: 1 } },
      filterOptions: signal({ states: [], namespaces: [] }),
      extraParams: signal({}),
      updateParams: () => false,
      filterTypes: [],
    });

    component.onBranchChange({ releaseId: 5, workingRelease });
    // The Core Component and Data Type lists search by themselves when their parameters change.
    return searched === undefined ? values['states'] : searched;
  }

  it('drops a Working branch state on a release', () => {
    expect(changeBranch(false, ['Candidate', 'WIP'])).toEqual(['WIP']);
  });

  it('drops release states on the Working branch', () => {
    expect(changeBranch(true, ['QA', 'Production'])).toEqual([]);
  });

  it('keeps the states that the new branch offers', () => {
    expect(changeBranch(true, ['Candidate', 'Published'])).toEqual(['Candidate', 'Published']);
  });
});
