import { ChangeDetectionStrategy, Component, Input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { MatTooltipModule } from '@angular/material/tooltip';
import { FaIconComponent } from '@fortawesome/angular-fontawesome';
import { TreeNodeDecoration, TreeNodeDecorator } from './tree-decorator';

/**
 * Draws what the decorators of a tree show on the row of a node, in the order of the decorators. A tree puts it in the
 * row where the decorations belong (the row template of each kind of tree), and gives it the node and the decorators.
 */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [MatIconModule, MatTooltipModule, FaIconComponent],
  selector: 'score-tree-decorations',
  // The element takes no place of its own, so what it draws lies in the row as if the row had drawn it.
  styleUrl: './tree-node-decorations.component.css',
  templateUrl: './tree-node-decorations.component.html'
})
export class TreeNodeDecorationsComponent<N> {

  @Input({ required: true }) node: N;
  @Input() decorators: TreeNodeDecorator<N>[] = [];

  decorations(): TreeNodeDecoration[] {
    return this.decorators.flatMap(decorator => decorator.decorationsFor(this.node));
  }
}
