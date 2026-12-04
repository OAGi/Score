import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { base64Decode } from '../utility';
import { StateProgressBarItem } from '../state-progress-bar/state-progress-bar';
import { StateDonutComponent } from './state-donut.component';
import { StateSummaryComponent } from './state-summary.component';
import { UserStateRankingComponent } from './user-state-ranking.component';
import { WorkItemListComponent } from './work-item-list.component';

function item(name: string, value: number, extra: any[] = []): StateProgressBarItem {
  return {
    name, value, disabled: false,
    href: ['/core_component', [{ key: 'states', value: name }, ...extra]],
    style: { bg_color: '#123456', text_color: '#fff' }
  };
}

describe('state dashboard components', () => {
  beforeEach(() => TestBed.configureTestingModule({ providers: [provideRouter([])] }));

  describe('StateSummaryComponent', () => {
    function render(total: StateProgressBarItem[], mine?: StateProgressBarItem[]) {
      const fixture = TestBed.createComponent(StateSummaryComponent);
      fixture.componentInstance.total = total;
      fixture.componentInstance.mine = mine;
      fixture.detectChanges();
      return fixture;
    }

    it('shows the total in the ring and a chip per non-empty state', () => {
      const el: HTMLElement = render([item('WIP', 3), item('Draft', 0), item('QA', 2)]).nativeElement;
      expect(el.querySelector('.total')?.textContent?.trim()).toBe('5');
      expect(Array.from(el.querySelectorAll('mat-chip')).map(c => c.textContent?.trim())).toEqual(['WIP 3', 'QA 2']);
    });

    it('shows a second donut, with its own chips, for the user\'s own items', () => {
      const el: HTMLElement = render([item('WIP', 3)], [item('WIP', 1)]).nativeElement;
      expect(Array.from(el.querySelectorAll('.figure .total')).map(t => t.textContent?.trim())).toEqual(['3', '1']);
      expect(Array.from(el.querySelectorAll('mat-chip')).map(c => c.textContent?.trim())).toEqual(['WIP 3', 'WIP 1']);
    });

    it('shows one donut without the user\'s own items, and no chip when there is nothing', () => {
      expect(render([item('WIP', 3)]).nativeElement.querySelectorAll('.figure').length).toBe(1);
      expect(render([item('WIP', 0)]).nativeElement.querySelectorAll('mat-chip').length).toBe(0);
    });

    it('shows its own skeleton on init until total data arrives', () => {
      const fixture = TestBed.createComponent(StateSummaryComponent);
      fixture.detectChanges();
      const el: HTMLElement = fixture.nativeElement;
      expect(el.querySelector('.total-skeleton')).toBeTruthy();
      expect(el.querySelector('.states-skeleton')).toBeTruthy();
      expect(el.querySelector('text.total')).toBeNull();

      fixture.componentRef.setInput('total', [item('WIP', 4)]);
      fixture.detectChanges();
      expect(el.querySelector('.total-skeleton')).toBeNull();
      expect(el.querySelector('text.total')?.textContent?.trim()).toBe('4');
    });
  });

  describe('StateDonutComponent', () => {
    function render(items: StateProgressBarItem[]) {
      const fixture = TestBed.createComponent(StateDonutComponent);
      fixture.componentInstance.data = items;
      fixture.detectChanges();
      return fixture;
    }

    it('opens the pages that the item names, as its chip does', () => {
      const destinations = [
        { label: 'Core Components (2)', route: '/core_component', queryParams: { q: 'a' } },
        { label: 'Code Lists (1)', route: '/code_list', queryParams: { q: 'b' } }
      ];
      const fixture = render([{ ...item('WIP', 3), destinations }]);
      const segment = fixture.componentInstance.segments[0];
      expect(fixture.componentInstance.destinationsOf(segment.item)).toEqual(destinations);
    });

    it('opens the list of its href when the item names no page, and nothing when disabled', () => {
      const fixture = render([item('WIP', 3), { ...item('QA', 1), disabled: true }]);
      const [wip, qa] = fixture.componentInstance.segments;
      expect(fixture.componentInstance.destinationsOf(wip.item).map(d => d.route)).toEqual(['/core_component']);
      expect(fixture.componentInstance.destinationsOf(qa.item)).toEqual([]);
    });
  });

  describe('UserStateRankingComponent', () => {
    const states = [{ state: 'WIP', background: '#f00', font: '#fff' }, { state: 'Draft', background: '#00f', font: '#fff' }];
    const rows = [
      { username: 'a', WIP: 1, Draft: 0, total: 1 },
      { username: 'b', WIP: 4, Draft: 2, total: 6 },
      { username: 'c', WIP: 0, Draft: 3, total: 3 },
      { username: 'zero', WIP: 0, Draft: 0, total: 0 },
    ];

    function render(limit = 5) {
      const fixture = TestBed.createComponent(UserStateRankingComponent);
      fixture.componentInstance.states = states;
      fixture.componentInstance.baseParams = [{ key: 'releaseId', value: 7 }];
      fixture.componentInstance.limit = limit;
      fixture.componentInstance.rows = rows;
      fixture.detectChanges();
      return fixture;
    }

    const users = (el: HTMLElement) => Array.from(el.querySelectorAll('a.user')).map(e => e.textContent?.trim());

    it('lists the users by total, largest first, leaving out users without items', () => {
      expect(users(render().nativeElement)).toEqual(['b', 'c', 'a']);
    });

    it('shows only the top users until all are asked for', () => {
      const fixture = render(2);
      const el: HTMLElement = fixture.nativeElement;
      expect(users(el)).toEqual(['b', 'c']);
      (el.querySelector('.more') as HTMLButtonElement).click();
      fixture.detectChanges();
      expect(users(el)).toEqual(['b', 'c', 'a']);
    });

    it('says what there is none of, when no user has an item', () => {
      const fixture = TestBed.createComponent(UserStateRankingComponent);
      fixture.componentInstance.emptyText = 'No BIEs yet';
      fixture.componentRef.setInput('rows', []);
      fixture.detectChanges();
      expect(fixture.nativeElement.textContent).toContain('No BIEs yet');
    });

    it('links a segment to the owner, the state and the base filter', () => {
      const el: HTMLElement = render().nativeElement;
      const seg = el.querySelector('a.seg') as HTMLAnchorElement;
      expect(seg.textContent?.trim()).toBe('4');
      const q = new URL(seg.href).searchParams.get('q');
      expect(base64Decode(q!)).toBe('states=WIP&ownerLoginIdList=b&releaseId=7');
    });

    it('does not insert the destination menu host into the row grid when clicking a user name', () => {
      const destinations = [
        { label: 'Core Components (4)', route: '/core_component', queryParams: { q: 'cc' } },
        { label: 'Data Types (2)', route: '/data_type', queryParams: { q: 'dt' } },
      ];
      const fixture = TestBed.createComponent(UserStateRankingComponent);
      fixture.componentInstance.states = states;
      fixture.componentInstance.baseParams = [{ key: 'releaseId', value: 7 }];
      fixture.componentInstance.destinationsOf = () => destinations;
      fixture.componentInstance.rows = rows;
      fixture.detectChanges();

      const row = fixture.nativeElement.querySelector('.rank-row') as HTMLElement;
      const childrenBefore = Array.from(row.children).map(el => el.className);
      const user = row.querySelector('a.user') as HTMLAnchorElement;

      user.click();
      fixture.detectChanges();

      expect(row.querySelector('score-destination-menu')).toBeNull();
      expect(Array.from(row.children).map(el => el.className)).toEqual(childrenBefore);
      expect(document.body.querySelector('score-destination-menu')).toBeTruthy();
      expect(Array.from(document.querySelectorAll('.mat-mdc-menu-item')).map(e => e.textContent?.trim())).toEqual([
        'Core Components (4)',
        'Data Types (2)',
      ]);
      fixture.destroy();
      expect(document.body.querySelector('score-destination-menu')).toBeNull();
    });
    it('shows its own skeleton on init until rows arrive', () => {
      const fixture = TestBed.createComponent(UserStateRankingComponent);
      fixture.componentInstance.emptyText = 'No BIEs yet';
      fixture.detectChanges();
      const el: HTMLElement = fixture.nativeElement;
      expect(el.querySelector('.ranking-skeleton')).toBeTruthy();
      expect(el.querySelector('.empty')).toBeNull();

      fixture.componentRef.setInput('rows', []);
      fixture.detectChanges();
      expect(el.querySelector('.ranking-skeleton')).toBeNull();
      expect(el.querySelector('.empty')?.textContent?.trim()).toBe('No BIEs yet');
    });
  });

  describe('WorkItemListComponent', () => {
    it('shows skeleton cards on init until items arrive', () => {
      const fixture = TestBed.createComponent(WorkItemListComponent);
      fixture.componentInstance.emptyText = 'No recent work';
      fixture.detectChanges();
      const el: HTMLElement = fixture.nativeElement;
      expect(el.querySelectorAll('score-work-item-card .work-item-skeleton').length).toBe(4);
      expect(el.querySelector('.work-empty')).toBeNull();

      fixture.componentRef.setInput('items', []);
      fixture.detectChanges();
      expect(el.querySelectorAll('score-work-item-card .work-item-skeleton').length).toBe(0);
      expect(el.querySelector('.work-empty')?.textContent?.trim()).toBe('No recent work');
    });
  });
});
