import { Component, computed, inject } from '@angular/core';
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
  protected readonly groups = [
    {
      title: 'Governance',
      links: [
        { path: '/recalls', label: 'Recalls' },
        { path: '/reviews', label: 'Review queue' },
        { path: '/grants', label: 'Agent grants' },
      ],
    },
    {
      title: 'Knowledge',
      links: [
        { path: '/spaces', label: 'Spaces' },
        { path: '/connectors', label: 'Connectors' },
        { path: '/pipeline', label: 'Pipeline' },
      ],
    },
    {
      title: 'Compliance',
      links: [
        { path: '/breach-reports', label: 'Breach reports' },
        { path: '/notification-templates', label: 'Notification templates' },
        { path: '/audit', label: 'Usage trace' },
        { path: '/actions', label: 'Action log' },
      ],
    },
  ];
  protected readonly initials = computed(() =>
    (this.auth.displayName() ?? '?')
      .split(/\s+/)
      .map((part) => part.charAt(0))
      .join('')
      .slice(0, 2)
      .toUpperCase(),
  );
}
