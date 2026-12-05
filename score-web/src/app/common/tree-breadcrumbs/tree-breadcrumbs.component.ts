import { ChangeDetectionStrategy, AfterViewChecked, Component, ElementRef, EventEmitter, Input, Output, ViewChild } from '@angular/core';

export interface TreeBreadcrumbNode {
  name: string;
  displayName?: string;
}

/** Path from the root to the selected tree node; keeps the last (current) item visible when the path overflows. */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  host: { style: 'display: contents' },
  selector: 'score-tree-breadcrumbs',
  templateUrl: './tree-breadcrumbs.component.html'
})
export class TreeBreadcrumbsComponent<N extends TreeBreadcrumbNode = TreeBreadcrumbNode> implements AfterViewChecked {

  @Input() nodes: N[] | null | undefined;
  /** Element id of the path, for a screen that shows more than one. */
  @Input() wrapId = 'tree-breadcrumbs-wrap';
  @Output() nodeClick = new EventEmitter<N>();

  @ViewChild('wrap') wrap: ElementRef<HTMLElement> | undefined;

  ngAfterViewChecked(): void {
    const breadcrumbs = this.wrap?.nativeElement;
    if (!breadcrumbs) {
      return;
    }
    if (breadcrumbs.scrollWidth > breadcrumbs.clientWidth) {
      breadcrumbs.scrollLeft = breadcrumbs.scrollWidth - breadcrumbs.clientWidth;
      breadcrumbs.classList.add('inner-box');
    } else {
      breadcrumbs.scrollLeft = 0;
      breadcrumbs.classList.remove('inner-box');
    }
  }
}
