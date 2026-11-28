import { DestroyRef, Service, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { ApiClient } from '../api/api-client';
import { ApiResult } from '../api/api.models';
import { LoginResult, Session, UserSummary } from './auth.models';

const STORAGE_KEY = 'jlearning.session';

/** Holds the signed-in session (LRN-02) and exposes it as signals. */
@Service()
export class AuthService {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly session = signal<Session | null>(readStoredSession());
  private expiryTimer: ReturnType<typeof setTimeout> | undefined;

  readonly user = computed(() => this.session()?.user ?? null);
  readonly accessToken = computed(() => this.session()?.accessToken ?? null);
  readonly isAuthenticated = computed(() => this.session() !== null);
  readonly isAdmin = computed(() => this.user()?.roles.includes('ADMIN') ?? false);

  constructor() {
    this.scheduleExpiry(this.session());
    inject(DestroyRef).onDestroy(() => clearTimeout(this.expiryTimer));
  }

  async login(username: string, password: string): Promise<ApiResult<LoginResult>> {
    const result = await this.api.post<LoginResult>('/auth/login', { username, password });
    if (result.success && result.data) {
      const { accessToken, expiresAt, user } = result.data;
      this.setSession({ accessToken, expiresAt, user });
    }
    return result;
  }

  register(username: string, email: string, password: string): Promise<ApiResult<UserSummary>> {
    return this.api.post<UserSummary>('/auth/register', { username, email, password });
  }

  /** Ends the session on the client. The server call is best effort. */
  async logout(): Promise<void> {
    if (this.isAuthenticated()) {
      await this.api.post<void>('/auth/logout');
    }
    this.clearSession();
    await this.router.navigateByUrl('/login');
  }

  /** Drops the session without calling the server, e.g. after a 401 or token expiry. */
  clearSession(): void {
    this.setSession(null);
  }

  private setSession(session: Session | null): void {
    this.session.set(session);
    try {
      if (session) {
        localStorage.setItem(STORAGE_KEY, JSON.stringify(session));
      } else {
        localStorage.removeItem(STORAGE_KEY);
      }
    } catch {
      // Storage may be unavailable (private mode); the in-memory session still works.
    }
    this.scheduleExpiry(session);
  }

  private scheduleExpiry(session: Session | null): void {
    clearTimeout(this.expiryTimer);
    if (!session) {
      return;
    }
    const remaining = Date.parse(session.expiresAt) - Date.now();
    // setTimeout overflows above ~24.8 days; tokens live far shorter than that.
    this.expiryTimer = setTimeout(
      () => {
        this.clearSession();
        void this.router.navigateByUrl('/login?expired=1');
      },
      Math.max(0, Math.min(remaining, 2_000_000_000)),
    );
  }
}

function readStoredSession(): Session | null {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) {
      return null;
    }
    const session = JSON.parse(raw) as Session;
    return Date.parse(session.expiresAt) > Date.now() ? session : null;
  } catch {
    return null;
  }
}
