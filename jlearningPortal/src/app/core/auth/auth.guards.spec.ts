import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import {
  ActivatedRouteSnapshot,
  RouterStateSnapshot,
  UrlTree,
  provideRouter,
} from '@angular/router';
import { adminGuard, authGuard, guestGuard } from './auth.guards';

function storeSession(roles: string[]): void {
  localStorage.setItem(
    'jlearning.session',
    JSON.stringify({
      accessToken: 't',
      expiresAt: new Date(Date.now() + 60_000).toISOString(),
      user: { id: 'u', username: 'u', email: 'u@example.com', roles },
    }),
  );
}

function run(guard: typeof authGuard, url = '/admin') {
  return TestBed.runInInjectionContext(() =>
    guard({} as ActivatedRouteSnapshot, { url } as RouterStateSnapshot),
  );
}

describe('auth guards', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
  });

  it('sends signed-out users to login with a return URL', () => {
    const result = run(authGuard, '/admin/content-sources');
    expect(result).toBeInstanceOf(UrlTree);
    expect((result as UrlTree).toString()).toBe('/login?returnUrl=%2Fadmin%2Fcontent-sources');
  });

  it('lets learners in but keeps them out of admin pages', () => {
    storeSession(['LEARNER']);
    expect(run(authGuard)).toBe(true);
    expect((run(adminGuard) as UrlTree).toString()).toBe('/');
  });

  it('lets admins into admin pages', () => {
    storeSession(['ADMIN', 'LEARNER']);
    expect(run(adminGuard)).toBe(true);
  });

  it('redirects signed-in users away from login', () => {
    storeSession(['LEARNER']);
    expect((run(guestGuard) as UrlTree).toString()).toBe('/');
  });
});
