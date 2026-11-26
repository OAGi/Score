import {signal} from '@angular/core';
import {of, Subject} from 'rxjs';
import {DtListComponent} from './dt-list.component';

describe('DtListComponent', () => {
  it('should be defined', () => {
    expect(DtListComponent).toBeTruthy();
  });

  it('shows the spinner until the DT that was chosen in the dialog is created', () => {
    const created = new Subject<{ manifestId: number }>();
    const component = Object.create(DtListComponent.prototype) as any;
    component.busy = signal(false);
    component.libraryChoice = {library: {libraryId: 1}};
    component.releaseChoice = {release: {releaseId: 2, workingRelease: true}};
    component.dialog = {open: () => ({afterClosed: () => of({manifestId: 3})})};
    component.nodeService = {createDt: () => created};
    component.router = {navigateByUrl: vi.fn()};

    component.createDt();
    expect(component.busy()).toBe(true);

    created.next({manifestId: 4});
    created.complete();
    expect(component.busy()).toBe(false);
  });
});
