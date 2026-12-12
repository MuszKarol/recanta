import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../core/auth';

@Component({
  selector: 'rc-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './shell.html',
  styleUrl: './shell.scss',
})
export class Shell {
  protected readonly auth = inject(AuthService);
  protected readonly links = [
    { path: '/recalls', label: 'Recalls' },
    { path: '/reviews', label: 'Review queue' },
    { path: '/spaces', label: 'Spaces' },
    { path: '/connectors', label: 'Connectors' },
    { path: '/pipeline', label: 'Pipeline' },
    { path: '/grants', label: 'Agent grants' },
    { path: '/notification-templates', label: 'Notification templates' },
    { path: '/breach-reports', label: 'Breach reports' },
    { path: '/audit', label: 'Usage trace' },
    { path: '/actions', label: 'Action log' },
  ];
}
