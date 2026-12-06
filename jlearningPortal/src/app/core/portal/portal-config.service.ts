import { HttpClient } from '@angular/common/http';
import { Service, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

export const DEFAULT_PORTAL_NAME = 'jLearning';

interface PortalConfig {
  readonly name?: string;
  readonly semanticSearch?: boolean;
}

/**
 * The portal's brand name, set by the server's `PORTAL_NAME` setting, and which optional features
 * are on. Loaded once at startup; if the server can't be reached it keeps the defaults (optional
 * features off) so the app still renders.
 */
@Service()
export class PortalConfigService {
  private readonly http = inject(HttpClient);
  private readonly _name = signal(DEFAULT_PORTAL_NAME);
  private readonly _semanticSearch = signal(false);

  readonly name = this._name.asReadonly();
  /** LRN-03: learners may search by meaning as well as by keyword. */
  readonly semanticSearch = this._semanticSearch.asReadonly();

  async load(): Promise<void> {
    try {
      const config = await firstValueFrom(this.http.get<PortalConfig>('/api/v1/portal-config'));
      const name = config?.name?.trim();
      if (name) {
        this._name.set(name);
      }
      this._semanticSearch.set(config?.semanticSearch === true);
    } catch {
      // Keep the defaults.
    }
  }
}
