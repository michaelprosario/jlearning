import { Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';

/**
 * Learner landing page. Recent podcasts (LRN-04) replace this placeholder in release slice 3,
 * once ingestion (slice 2) is importing episodes.
 */
@Component({
  selector: 'app-home-page',
  imports: [RouterLink],
  template: `
    <h1>Welcome, {{ username() }}</h1>
    <div class="empty-state">
      <h2>Recent podcasts are on the way</h2>
      <p>Episodes appear here once content sources are imported. Check back soon.</p>
      @if (isAdmin()) {
        <a class="button button--primary" routerLink="/admin/content-sources"
          >Manage content sources</a
        >
      }
    </div>
  `,
})
export class HomePage {
  private readonly auth = inject(AuthService);
  protected readonly username = computed(() => this.auth.user()?.username ?? '');
  protected readonly isAdmin = this.auth.isAdmin;
}
