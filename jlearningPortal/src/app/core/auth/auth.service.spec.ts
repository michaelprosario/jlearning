import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from './auth.service';

const user = {
  id: 'u1',
  username: 'alice',
  email: 'alice@example.com',
  roles: ['LEARNER'] as const,
};

function loginResponse(roles: readonly string[] = user.roles) {
  return {
    success: true,
    data: {
      accessToken: 'token-123',
      tokenType: 'Bearer',
      expiresAt: new Date(Date.now() + 3_600_000).toISOString(),
      user: { ...user, roles },
    },
    errorType: null,
    messages: [],
    validationErrors: [],
  };
}

@Component({ template: '' })
class Blank {}

describe('AuthService', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'login', component: Blank }]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('stores the session after a successful login', async () => {
    const auth = TestBed.inject(AuthService);
    const pending = auth.login('alice', 'a long password');
    http.expectOne('/api/v1/auth/login').flush(loginResponse());
    const result = await pending;

    expect(result.success).toBe(true);
    expect(auth.isAuthenticated()).toBe(true);
    expect(auth.accessToken()).toBe('token-123');
    expect(auth.isAdmin()).toBe(false);
    expect(localStorage.getItem('jlearning.session')).toContain('token-123');
  });

  it('recognizes admins from their roles', async () => {
    const auth = TestBed.inject(AuthService);
    const pending = auth.login('admin', 'a long password');
    http.expectOne('/api/v1/auth/login').flush(loginResponse(['ADMIN', 'LEARNER']));
    await pending;
    expect(auth.isAdmin()).toBe(true);
  });

  it('returns the failure without signing in when credentials are wrong', async () => {
    const auth = TestBed.inject(AuthService);
    const pending = auth.login('alice', 'wrong');
    http
      .expectOne('/api/v1/auth/login')
      .flush(
        {
          success: false,
          data: null,
          errorType: 'UNAUTHORIZED',
          messages: ['Invalid username or password.'],
          validationErrors: [],
        },
        { status: 401, statusText: 'Unauthorized' },
      );
    const result = await pending;

    expect(result.success).toBe(false);
    expect(result.messages).toEqual(['Invalid username or password.']);
    expect(auth.isAuthenticated()).toBe(false);
  });

  it('clears the session on logout', async () => {
    const auth = TestBed.inject(AuthService);
    const login = auth.login('alice', 'a long password');
    http.expectOne('/api/v1/auth/login').flush(loginResponse());
    await login;

    const logout = auth.logout();
    http
      .expectOne('/api/v1/auth/logout')
      .flush({ success: true, data: null, errorType: null, messages: [], validationErrors: [] });
    await logout;

    expect(auth.isAuthenticated()).toBe(false);
    expect(localStorage.getItem('jlearning.session')).toBeNull();
  });

  it('ignores an expired stored session', () => {
    localStorage.setItem(
      'jlearning.session',
      JSON.stringify({
        accessToken: 'old',
        expiresAt: new Date(Date.now() - 1000).toISOString(),
        user,
      }),
    );
    expect(TestBed.inject(AuthService).isAuthenticated()).toBe(false);
  });
});
