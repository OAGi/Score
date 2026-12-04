import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { OwnershipTransferRequestComponent } from './ownership-transfer-request.component';
import { WebPageInfoService } from '../../basis/basis.service';
import { WorkItemCard } from '../state-dashboard/work-item-card.component';

const BIE_CARD: WorkItemCard = {
  type: 'BIE',
  title: 'Purchase Order. Details',
  link: '/profile_bie/5',
  state: 'WIP',
  stateClass: 'bie-state',
  meta: [{ label: 'Branch', value: '10.13' }],
  details: [
    { label: 'Business contexts', value: 'Test, Sales' },
    { label: 'Definition', value: '', placeholder: 'No definition' },
    { label: 'Version', value: '1.1' }
  ]
};

describe('OwnershipTransferRequestComponent', () => {
  function render(inputs: Partial<OwnershipTransferRequestComponent> = {}) {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [OwnershipTransferRequestComponent],
      providers: [
        provideRouter([]),
        {
          provide: WebPageInfoService,
          useValue: { getComponentStateColorSet: (state: string) => state === 'WIP' ? { background: '#ff9800', font: '#ffffff' } : undefined }
        }
      ]
    });
    const fixture = TestBed.createComponent(OwnershipTransferRequestComponent);
    Object.assign(fixture.componentInstance, {
      subject: 'BIE', item: BIE_CARD, requester: 'asker', owner: 'owner', canAccept: true, ...inputs
    });
    fixture.detectChanges();
    const page = fixture.nativeElement as HTMLElement;
    const text = (id: string) => page.querySelector(`[data-id="${id}"]`)?.textContent?.trim();
    return { fixture, page, text };
  }

  it('shows the hand-over from the current owner to the new owner', () => {
    const { text } = render();

    expect(text('requester')).toBe('asker');
    expect(text('owner')).toBe('owner');
    expect(text('target')).toBe('asker');
  });

  it('shows the item as the card that the home page shows, with the information of the card', () => {
    const { page } = render();

    const card = page.querySelector('score-work-item-card') as HTMLElement;
    expect(card).not.toBeNull();
    expect(card.querySelector('.card-name')?.textContent?.trim()).toBe('Purchase Order. Details');
    expect(card.querySelector('.type')?.textContent?.trim()).toBe('BIE');
    expect(card.textContent).toContain('WIP');
    expect(card.textContent).toContain('Branch');
    expect(card.textContent).toContain('10.13');
    expect(card.textContent).toContain('Business contexts');
    expect(card.textContent).toContain('Test, Sales');
    expect(card.textContent).toContain('No definition');
    expect(card.textContent).toContain('Version');
    expect((card.querySelector('.card-name') as HTMLAnchorElement).getAttribute('href')).toBe('/profile_bie/5');
  });

  it('has one title, in the header of the card, whatever the page shows', () => {
    for (const inputs of [{}, { loading: true }, { problem: 'Something is wrong.' }, { item: undefined }]) {
      const { page } = render(inputs);

      expect(Array.from(page.querySelectorAll('h1, h2, h3')).map(e => e.textContent?.trim())).toEqual(['Ownership transfer request']);
      expect(page.querySelector('.box > .header')).not.toBeNull();
    }
  });

  it('has the primary button of the other pages for the answer, and the outlined one for cancel', () => {
    const { page } = render();

    const accept = page.querySelector('[data-id="accept"]') as HTMLElement;
    expect(accept.classList.contains('mat-mdc-unelevated-button')).toBe(true);
    expect(accept.getAttribute('color')).toBe('primary');
    expect(page.querySelector('[data-id="cancel"]')?.classList.contains('mat-mdc-outlined-button')).toBe(true);
  });

  it('lets the user accept only when the page says they can, and cancel unless the transfer is being made', () => {
    const busy = render({ canAccept: false, busy: true });

    expect((busy.page.querySelector('[data-id="accept"]') as HTMLButtonElement).disabled).toBe(true);
    expect((busy.page.querySelector('[data-id="cancel"]') as HTMLButtonElement).disabled).toBe(true);

    const ready = render();
    expect((ready.page.querySelector('[data-id="accept"]') as HTMLButtonElement).disabled).toBe(false);
    expect((ready.page.querySelector('[data-id="cancel"]') as HTMLButtonElement).disabled).toBe(false);
  });

  it('says what the two buttons do', () => {
    const { fixture, page } = render();
    let accepted = 0, cancelled = 0;
    fixture.componentInstance.accept.subscribe(() => accepted++);
    fixture.componentInstance.dismiss.subscribe(() => cancelled++);

    (page.querySelector('[data-id="accept"]') as HTMLButtonElement).click();
    (page.querySelector('[data-id="cancel"]') as HTMLButtonElement).click();

    expect([accepted, cancelled]).toEqual([1, 1]);
  });

  it('shows why the user cannot accept', () => {
    const { text } = render({ canAccept: false, warnings: [{ id: 'not-owner', text: 'You are not the owner.' }] });

    expect(text('not-owner')).toContain('You are not the owner.');
  });

  it('shows a problem with a way back, and no item, when the request cannot be shown', () => {
    const { page, text, fixture } = render({ problem: 'The requested BIE is unavailable.', backLabel: 'Back to BIE list' });
    let back = 0;
    fixture.componentInstance.dismiss.subscribe(() => back++);

    expect(text('problem')).toContain('The requested BIE is unavailable.');
    expect(page.querySelector('score-work-item-card')).toBeNull();
    expect(page.querySelector('[data-id="accept"]')).toBeNull();
    (page.querySelector('[data-id="back"]') as HTMLButtonElement).click();
    expect(text('back')).toBe('Back to BIE list');
    expect(back).toBe(1);
  });

  it('shows a spinner and nothing else while the request is read', () => {
    const { page } = render({ loading: true });

    expect(page.querySelector('mat-spinner')).not.toBeNull();
    expect(page.querySelector('score-work-item-card')).toBeNull();
  });

  it('draws nothing of the item before there is one', () => {
    const { page } = render({ item: undefined });

    expect(page.querySelector('score-work-item-card')).toBeNull();
    expect(page.querySelector('[data-id="accept"]')).toBeNull();
  });

  it('marks each user with the first letter of the login ID', () => {
    const { page } = render({ owner: 'oagis', requester: 'kelly' });

    expect(Array.from(page.querySelectorAll('.avatar')).map(e => e.textContent?.trim())).toEqual(['O', 'K']);
  });
});
