import { Routes } from '@angular/router';
import { authGuard } from './core/auth';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'recalls' },
  {
    path: '',
    canActivateChild: [authGuard],
    children: [
      {
        path: 'recalls',
        loadComponent: () => import('./features/recalls/recall-list').then((m) => m.RecallList),
      },
      {
        path: 'recalls/new',
        loadComponent: () => import('./features/recalls/recall-new').then((m) => m.RecallNew),
      },
      {
        path: 'recalls/:id',
        loadComponent: () => import('./features/recalls/recall-detail').then((m) => m.RecallDetail),
      },
      {
        path: 'remediations/:id',
        loadComponent: () =>
          import('./features/remediations/remediation-detail').then((m) => m.RemediationDetail),
      },
      {
        path: 'reviews',
        loadComponent: () => import('./features/reviews/review-queue').then((m) => m.ReviewQueue),
      },
      {
        path: 'spaces',
        loadComponent: () => import('./features/spaces/space-list').then((m) => m.SpaceList),
      },
      {
        path: 'spaces/:id',
        loadComponent: () => import('./features/spaces/space-detail').then((m) => m.SpaceDetail),
      },
      {
        path: 'documents/:id',
        loadComponent: () =>
          import('./features/spaces/document-detail').then((m) => m.DocumentDetail),
      },
      {
        path: 'pipeline',
        loadComponent: () =>
          import('./features/pipeline/pipeline-runs').then((m) => m.PipelineRuns),
      },
      {
        path: 'connectors',
        loadComponent: () => import('./features/connectors/connectors').then((m) => m.Connectors),
      },
      {
        path: 'grants',
        loadComponent: () => import('./features/grants/grants').then((m) => m.Grants),
      },
      {
        path: 'notification-templates',
        loadComponent: () =>
          import('./features/notifications/templates').then((m) => m.NotificationTemplates),
      },
      {
        path: 'breach-reports',
        loadComponent: () => import('./features/breach/breach-list').then((m) => m.BreachList),
      },
      {
        path: 'breach-reports/:id',
        loadComponent: () => import('./features/breach/breach-detail').then((m) => m.BreachDetail),
      },
      { path: 'audit', loadComponent: () => import('./features/audit/audit').then((m) => m.Audit) },
      {
        path: 'actions',
        loadComponent: () => import('./features/audit/action-log').then((m) => m.ActionLog),
      },
    ],
  },
  { path: '**', redirectTo: 'recalls' },
];
