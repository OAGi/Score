import { NgClass } from '@angular/common';
import {
  AfterViewInit,
  ChangeDetectionStrategy,
  ChangeDetectorRef,
  Component,
  DoCheck,
  ElementRef,
  EventEmitter,
  Input,
  NgZone,
  OnDestroy,
  Output,
  ViewChild,
  inject,
} from '@angular/core';
import { MatIcon } from '@angular/material/icon';
import { ModuleElement, Tile } from '../domain/module';

const SCROLL_EPSILON = 4;

export interface ModuleFinderElementEvent {
  tile: Tile;
  element: ModuleElement;
}

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [NgClass, MatIcon],
  selector: 'score-module-finder',
  styleUrl: './module-finder.component.css',
  templateUrl: './module-finder.component.html',
})
export class ModuleFinderComponent implements AfterViewInit, DoCheck, OnDestroy {
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly ngZone = inject(NgZone);

  @Input() tiles: Tile[] = [];
  @Input() editable = false;
  @Input() isBlocked: ((element: ModuleElement) => boolean) | null = null;

  @Output() elementClick = new EventEmitter<ModuleFinderElementEvent>();
  @Output() editClick = new EventEmitter<ModuleFinderElementEvent>();
  @Output() addClick = new EventEmitter<Tile>();

  @ViewChild('finderWrapper') finderWrapper?: ElementRef<HTMLDivElement>;

  canScrollLeft = false;
  canScrollRight = false;

  private lastTileCount = 0;
  private resizeObserver?: ResizeObserver;

  ngAfterViewInit(): void {
    const wrapper = this.finderWrapper?.nativeElement;
    if (wrapper && typeof ResizeObserver !== 'undefined') {
      this.resizeObserver = new ResizeObserver(() => {
        this.ngZone.run(() => this.updateScrollState());
      });
      this.resizeObserver.observe(wrapper);
    }
    this.scheduleScrollUpdate(false);
  }

  ngDoCheck(): void {
    const currentCount = this.tiles?.length ?? 0;
    if (currentCount !== this.lastTileCount) {
      const grew = currentCount > this.lastTileCount;
      this.lastTileCount = currentCount;
      this.scheduleScrollUpdate(grew);
    }
  }

  ngOnDestroy(): void {
    this.resizeObserver?.disconnect();
  }

  onElementClick(tile: Tile, element: ModuleElement): void {
    this.elementClick.emit({ tile, element });
  }

  onEditClick(tile: Tile, element: ModuleElement): void {
    this.editClick.emit({ tile, element });
  }

  onAddClick(tile: Tile): void {
    this.addClick.emit(tile);
  }

  isElementBlocked(element: ModuleElement): boolean {
    return this.isBlocked ? this.isBlocked(element) : false;
  }

  onScroll(): void {
    this.updateScrollState();
  }

  scrollByColumn(direction: -1 | 1): void {
    const wrapper = this.finderWrapper?.nativeElement;
    if (!wrapper) {
      return;
    }
    const firstColumn = wrapper.querySelector('.finder-grid') as HTMLElement | null;
    const step = firstColumn?.offsetWidth || Math.max(wrapper.clientWidth / 2, 200);
    if (typeof wrapper.scrollBy === 'function') {
      wrapper.scrollBy({ left: direction * step, behavior: 'smooth' });
    } else {
      wrapper.scrollLeft += direction * step;
    }
  }

  updateScrollState(): void {
    const wrapper = this.finderWrapper?.nativeElement;
    if (!wrapper) {
      return;
    }
    const maxScrollLeft = wrapper.scrollWidth - wrapper.clientWidth;
    const nextLeft = wrapper.scrollLeft > SCROLL_EPSILON;
    const nextRight = maxScrollLeft > SCROLL_EPSILON && wrapper.scrollLeft < maxScrollLeft - SCROLL_EPSILON;
    if (nextLeft !== this.canScrollLeft || nextRight !== this.canScrollRight) {
      this.canScrollLeft = nextLeft;
      this.canScrollRight = nextRight;
      this.cdr.markForCheck();
    }
  }

  private scheduleScrollUpdate(scrollToEnd: boolean): void {
    const run = () => {
      const wrapper = this.finderWrapper?.nativeElement;
      if (!wrapper) {
        return;
      }
      if (scrollToEnd && wrapper.scrollWidth - wrapper.clientWidth > SCROLL_EPSILON) {
        if (typeof wrapper.scrollTo === 'function') {
          wrapper.scrollTo({ left: wrapper.scrollWidth, behavior: 'smooth' });
        } else {
          wrapper.scrollLeft = wrapper.scrollWidth;
        }
      }
      this.ngZone.run(() => this.updateScrollState());
    };

    if (typeof requestAnimationFrame === 'function') {
      requestAnimationFrame(run);
    } else {
      setTimeout(run, 0);
    }
  }
}
