import { Component, ElementRef, computed, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  ActivatedRouteSnapshot,
  NavigationEnd,
  Router,
  RouterLink,
  RouterLinkActive,
  RouterOutlet,
} from '@angular/router';
import { filter } from 'rxjs';
import { AuthService } from './core/auth/auth.service';
import { PortalConfigService } from './core/portal/portal-config.service';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './app.html',
  styleUrl: './app.scss',
  host: { '(document:keydown.escape)': 'closeMenu()' },
})
export class App {
  protected readonly auth = inject(AuthService);
  protected readonly portalName = inject(PortalConfigService).name;
  /** Up to two initials of the brand name for the logo badge. */
  protected readonly brandMark = computed(() =>
    this.portalName()
      .split(/\s+/)
      .map((w) => w[0])
      .join('')
      .slice(0, 2),
  );
  private readonly main = viewChild.required<ElementRef<HTMLElement>>('main');

  /** The mobile navigation disclosure. Ignored by CSS on wide screens. */
  protected readonly menuOpen = signal(false);
  /** Routes with `data: { fullBleed: true }` (the splash page) span the whole viewport. */
  protected readonly fullBleed = signal(false);

  constructor() {
    const router = inject(Router);
    // Move focus to the new page after navigation, so screen reader users hear the change.
    let first = true;
    router.events
      .pipe(
        filter((e) => e instanceof NavigationEnd),
        takeUntilDestroyed(),
      )
      .subscribe(() => {
        this.menuOpen.set(false);
        this.fullBleed.set(isFullBleed(router.routerState.snapshot.root));
        if (first) {
          first = false;
          return;
        }
        queueMicrotask(() => this.main().nativeElement.focus({ preventScroll: false }));
      });
  }

  protected toggleMenu(): void {
    this.menuOpen.update((open) => !open);
  }

  protected closeMenu(): void {
    this.menuOpen.set(false);
  }

  protected logout(): void {
    void this.auth.logout();
  }
}

function isFullBleed(route: ActivatedRouteSnapshot): boolean {
  let current: ActivatedRouteSnapshot | null = route;
  while (current) {
    if (current.data['fullBleed'] === true) {
      return true;
    }
    current = current.firstChild;
  }
  return false;
}
