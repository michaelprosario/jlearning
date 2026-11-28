import { Routes } from '@angular/router';
import { adminGuard, authGuard, guestGuard } from './core/auth/auth.guards';

export const routes: Routes = [
  {
    path: 'login',
    canActivate: [guestGuard],
    title: 'Sign in · jLearning',
    loadComponent: () => import('./features/auth/login-page').then((m) => m.LoginPage),
  },
  {
    path: 'register',
    canActivate: [guestGuard],
    title: 'Create account · jLearning',
    loadComponent: () => import('./features/auth/register-page').then((m) => m.RegisterPage),
  },
  {
    path: 'admin',
    canActivate: [authGuard, adminGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'content-sources' },
      {
        path: 'content-sources',
        title: 'Content sources · jLearning',
        loadComponent: () =>
          import('./features/admin/content-sources/content-sources-page').then(
            (m) => m.ContentSourcesPage,
          ),
      },
      {
        path: 'content-sources/new',
        title: 'Add content source · jLearning',
        loadComponent: () =>
          import('./features/admin/content-sources/content-source-form-page').then(
            (m) => m.ContentSourceFormPage,
          ),
      },
      {
        path: 'ingestion',
        title: 'Ingestion · jLearning',
        loadComponent: () =>
          import('./features/admin/ingestion/ingestion-runs-page').then((m) => m.IngestionRunsPage),
      },
      {
        path: 'ingestion/runs/:id',
        title: 'Ingestion run · jLearning',
        loadComponent: () =>
          import('./features/admin/ingestion/ingestion-run-page').then((m) => m.IngestionRunPage),
      },
      {
        path: 'content-sources/:id/edit',
        title: 'Edit content source · jLearning',
        loadComponent: () =>
          import('./features/admin/content-sources/content-source-form-page').then(
            (m) => m.ContentSourceFormPage,
          ),
      },
    ],
  },
  {
    path: '',
    pathMatch: 'full',
    canActivate: [authGuard],
    title: 'Home · jLearning',
    loadComponent: () => import('./features/home/home-page').then((m) => m.HomePage),
  },
  { path: '**', redirectTo: '' },
];
