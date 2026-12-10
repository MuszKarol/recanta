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
    ],
  },
  { path: '**', redirectTo: 'recalls' },
];
