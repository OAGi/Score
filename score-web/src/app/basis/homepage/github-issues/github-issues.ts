import { LibraryIssue, LibraryMilestone, LinkedComponent } from '../../../cc-management/domain/github-integration.service';
import { CompactRecord } from '../../../common/record-compact-row/record-compact-row.component';

/** The title that the server gives to the milestone of the issues that have none. */
export const NO_MILESTONE = 'No milestone';

const isVersion = (title: string) => /^v?\d/.test(title);

/**
 * The milestones in the order they are listed in: versions first, the highest on top (10.13.10 above
 * 10.13.2), then the other milestones, then the issues without one.
 */
export function sortMilestones(milestones: LibraryMilestone[]): LibraryMilestone[] {
  const rank = (title: string) => title === NO_MILESTONE ? 2 : isVersion(title) ? 0 : 1;
  return [...milestones]
    .sort((a, b) => rank(a.title) - rank(b.title) || b.title.localeCompare(a.title, undefined, { numeric: true }));
}

/** The milestones whose title has the text anywhere in it, whatever its case. */
export function searchMilestones(milestones: LibraryMilestone[], text: string): LibraryMilestone[] {
  const wanted = text.trim().toLowerCase();
  return wanted ? milestones.filter(m => m.title.toLowerCase().includes(wanted)) : milestones;
}

/** The milestone to show first: the one chosen last time, else the first with an open issue. */
export function defaultMilestone(milestones: LibraryMilestone[], savedTitle?: string): LibraryMilestone | undefined {
  return milestones.find(m => m.title === savedTitle)
    || milestones.find(m => m.openCount > 0)
    || milestones[0];
}

/** How an issue is named: by its number alone in the default repository, with its repository elsewhere. */
export function issueLabel({ issue, defaultRepository }: LibraryIssue): string {
  return (defaultRepository ? '' : issue.repoOwner + '/' + issue.repoName) + '#' + issue.issueNumber;
}

/** An issue as one block, for a narrow table; its linked components are put under it. */
export function compactIssue(entry: LibraryIssue): CompactRecord {
  const { issue, linkedAt } = entry;
  const assignees = (issue.assignees || []).map(a => a.login).join(', ');
  return {
    title: issue.title || issueLabel(entry),
    meta: [
      { value: issueLabel(entry), href: issue.htmlUrl },
      ...(assignees ? [{ label: 'Assignees', value: assignees }] : [])
    ],
    updated: { when: linkedAt, label: 'Linked' }
  };
}

export function componentLink(component: LinkedComponent): string {
  switch (component.ccType) {
    case 'DT':
      return '/data_type/' + component.manifestId;
    case 'CODE_LIST':
      return '/code_list/' + component.manifestId;
    case 'AGENCY_ID_LIST':
      return '/agency_id_list/' + component.manifestId;
    default:
      return '/core_component/' + component.ccType.toLowerCase() + '/' + component.manifestId;
  }
}
