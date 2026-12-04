import {
  compactIssue, componentLink, defaultMilestone, issueLabel, NO_MILESTONE, searchMilestones, sortMilestones
} from './github-issues';

describe('GitHub Issues', () => {
  const entry = (issueNumber: number, assignees: string[] = []) => ({
    linkedAt: '2026-01-01T00:00:00',
    defaultRepository: true,
    issue: {
      linkId: null, repoOwner: 'OAGi', repoName: 'oagis', issueNumber, state: 'open',
      assignees: assignees.map(login => ({ login }))
    },
    components: []
  });

  const milestones = (...titles: string[]) => sortMilestones(titles.map(title => milestone(title)));
  const milestone = (title: string, openCount = 1) =>
    ({ title, openCount, closedCount: 0, myOpenCount: 0, myClosedCount: 0 });

  it('lists the highest version first, then the other milestones, then none', () => {
    expect(milestones('10.13.2', NO_MILESTONE, 'Backlog', '10.13.10').map(m => m.title))
      .toEqual(['10.13.10', '10.13.2', 'Backlog', NO_MILESTONE]);
  });

  it('finds milestones by any part of their title, whatever its case', () => {
    const groups = milestones('10.13.4', '10.12', 'Backlog');
    const found = (text: string) => searchMilestones(groups, text).map(g => g.title);
    expect(found('13.4')).toEqual(['10.13.4']);
    expect(found(' BACK ')).toEqual(['Backlog']);
    expect(found('')).toEqual(['10.13.4', '10.12', 'Backlog']);
    expect(found('zzz')).toEqual([]);
  });

  it('shows the saved milestone, else the first with an open issue', () => {
    const groups = [milestone('10.14', 0), milestone('10.13.4'), milestone('10.13.1')];
    expect(defaultMilestone(groups, '10.13.1').title).toBe('10.13.1');
    expect(defaultMilestone(groups).title).toBe('10.13.4');
    expect(defaultMilestone(groups, 'gone').title).toBe('10.13.4');
    expect(defaultMilestone([milestone('10.14', 0)]).title).toBe('10.14');
    expect(defaultMilestone([])).toBeUndefined();
  });

  it('makes one block of an issue, without an assignee line when nobody is assigned', () => {
    const record = compactIssue(entry(7, ['a', 'b']));
    expect(record.meta.map(m => m.value)).toEqual(['#7', 'a, b']);
    expect(record.updated).toEqual({ when: '2026-01-01T00:00:00', label: 'Linked' });
    expect(record.title).toBe('#7');
    expect(compactIssue(entry(8)).meta.length).toBe(1);
  });

  it('names an issue by its number in the default repository, and with its repository elsewhere', () => {
    expect(issueLabel(entry(7))).toBe('#7');
    const elsewhere = { ...entry(7), defaultRepository: false };
    expect(issueLabel(elsewhere)).toBe('OAGi/oagis#7');
    expect(compactIssue(elsewhere).meta[0].value).toBe('OAGi/oagis#7');
  });

  it('links each component type to its page', () => {
    const link = (ccType: string) =>
      componentLink({ ccType, manifestId: 5, name: '', state: '', ownerLoginId: '', releaseNum: '' });
    expect(link('ACC')).toBe('/core_component/acc/5');
    expect(link('BCCP')).toBe('/core_component/bccp/5');
    expect(link('DT')).toBe('/data_type/5');
    expect(link('CODE_LIST')).toBe('/code_list/5');
    expect(link('AGENCY_ID_LIST')).toBe('/agency_id_list/5');
  });
});
