import { Routes } from '@angular/router';
import { adminGuard, authGuard, guestGuard, guestMatch } from './core/auth/auth.guards';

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
        path: 'content-sources/import',
        title: 'Import from OPML · jLearning',
        // Warns before leaving while sources are still being imported.
        canDeactivate: [(page: { canLeave(): boolean }) => page.canLeave()],
        loadComponent: () =>
          import('./features/admin/content-sources/opml-import/opml-import-page').then(
            (m) => m.OpmlImportPage,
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
    canMatch: [guestMatch],
    title: 'jLearning · Tech talks and podcasts for software developers',
    data: { fullBleed: true },
    loadComponent: () => import('./features/welcome/welcome-page').then((m) => m.WelcomePage),
  },
  {
    path: '',
    pathMatch: 'full',
    canActivate: [authGuard],
    title: 'Recent podcasts · jLearning',
    loadComponent: () => import('./features/podcasts/recent-page').then((m) => m.RecentPage),
  },
  {
    path: 'search',
    canActivate: [authGuard],
    title: 'Search podcasts · jLearning',
    loadComponent: () => import('./features/podcasts/search-page').then((m) => m.SearchPage),
  },
  {
    path: 'bookmarks',
    canActivate: [authGuard],
    title: 'My bookmarks · jLearning',
    loadComponent: () => import('./features/podcasts/bookmarks-page').then((m) => m.BookmarksPage),
  },
  {
    path: 'podcasts/:id',
    canActivate: [authGuard],
    title: 'Podcast · jLearning',
    loadComponent: () =>
      import('./features/podcasts/podcast-details-page').then((m) => m.PodcastDetailsPage),
  },
  { path: '**', redirectTo: '' },
];
