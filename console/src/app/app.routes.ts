import { Routes } from '@angular/router';
import { authGuard } from './core/auth';

export const routes: Routes = [
  {
    path: '',
    canActivateChild: [authGuard],
    children: [],
  },
];
