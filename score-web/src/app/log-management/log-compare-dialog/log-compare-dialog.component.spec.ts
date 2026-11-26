import {ComponentFixture, TestBed} from '@angular/core/testing';
import {MAT_DIALOG_DATA, MatDialogRef} from '@angular/material/dialog';
import {NoopAnimationsModule} from '@angular/platform-browser/animations';
import {of} from 'rxjs';
import {LogService} from '../domain/log.service';
import {LogCompareDialogComponent} from './log-compare-dialog.component';

const bcc = (entityType: string, defaultValue: string | null, fixedValue: string | null) => ({
  guid: 'bcc-guid',
  // The server writes the component in lower case.
  component: 'bcc',
  toBccp: {den: 'Amount. Amount'},
  cardinalityMin: 0,
  cardinalityMax: 1,
  entityType,
  defaultValue,
  fixedValue,
});

const acc = (...associations: object[]) => ({
  guid: 'acc-guid',
  component: 'acc',
  associations,
});

describe('LogCompareDialogComponent', () => {
  let fixture: ComponentFixture<LogCompareDialogComponent>;

  const open = (before: object, after: object) => {
    const snapshots = new Map<number, object>([[1, before], [2, after]]);
    TestBed.configureTestingModule({
      imports: [NoopAnimationsModule],
      providers: [
        {provide: LogService, useValue: {getSnapshot: (id: number) => of(snapshots.get(id))}},
        {provide: MatDialogRef, useValue: {close: () => undefined}},
        {provide: MAT_DIALOG_DATA, useValue: {before: 1, after: 2}},
      ],
    });
    fixture = TestBed.createComponent(LogCompareDialogComponent);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  };

  const labelsOfCards = (el: HTMLElement) =>
    Array.from(el.querySelectorAll('.association-box mat-label')).map(label => label.textContent.trim());

  it('shows the Entity Type, Default Value and Fixed Value of a BCC and highlights the changed one', () => {
    const el = open(acc(bcc('Element', null, null)), acc(bcc('Attribute', 'a', 'b')));

    const labels = labelsOfCards(el);
    expect(labels.filter(label => label === 'Entity Type').length).toBe(2);
    expect(labels.filter(label => label === 'Default Value').length).toBe(2);
    expect(labels.filter(label => label === 'Fixed Value').length).toBe(2);
    const entityTypes = Array.from(el.querySelectorAll<HTMLInputElement>('input[placeholder="Entity Type"]'));
    expect(entityTypes.map(input => input.value)).toEqual(['Element', 'Attribute']);
    expect(entityTypes.every(input => input.classList.contains('Modified'))).toBe(true);
  });

  it('shows the BCC fields also when the BCC is only in one of the revisions', () => {
    const el = open(acc(), acc(bcc('Element', null, null)));

    expect(labelsOfCards(el).filter(label => label === 'Entity Type').length).toBe(2);
  });

  it('does not show the BCC fields of an ASCC', () => {
    const ascc = {guid: 'ascc-guid', component: 'ascc', toAsccp: {den: 'Party. Party'}, cardinalityMin: 0, cardinalityMax: 1};
    const el = open(acc(ascc), acc(ascc));

    expect(labelsOfCards(el)).not.toContain('Entity Type');
  });
});
