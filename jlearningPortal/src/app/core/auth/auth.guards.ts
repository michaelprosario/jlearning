import { inject } from '@angular/core';
import { CanActivateFn, CanMatchFn, Router } from '@angular/router';
import { AuthService } from './auth.service';

/** Learner features require a signed-in user (LRN-02). */
export const authGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService);
  return auth.isAuthenticated()
    ? true
    : inject(Router).createUrlTree(['/login'], { queryParams: { returnUrl: state.url } });
};

/** Admin pages require the ADMIN role (NFR-04). The API enforces this too. */
export const adminGuard: CanActivateFn = () =>
  inject(AuthService).isAdmin() ? true : inject(Router).createUrlTree(['/']);

/** Signed-in users skip the login and registration pages. */
export const guestGuard: CanActivateFn = () =>
  inject(AuthService).isAuthenticated() ? inject(Router).createUrlTree(['/']) : true;

/**
 * Matches only for signed-out visitors, so `/` shows the splash page to guests and falls through
 * to the Recent page for signed-in learners.
 */
export const guestMatch: CanMatchFn = () => !inject(AuthService).isAuthenticated();
