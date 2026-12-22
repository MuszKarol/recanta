import { Component, computed, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../core/auth';

interface Link {
  path: string;
  label: string;
  /** The scope the page's first request needs. */
  scope?: string;
}

const GROUPS: { title: string; links: Link[] }[] = [
  {
    title: 'Governance',
    links: [
      { path: '/recalls', scope: 'recall:read', label: 'Recalls' },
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
      { path: '/breach-reports', scope: 'recall:read', label: 'Breach reports' },
      { path: '/notification-templates', scope: 'recall:read', label: 'Notification templates' },
      { path: '/audit', scope: 'trace:read', label: 'Usage trace' },
      { path: '/actions', scope: 'audit:read', label: 'Action log' },
    ],
  },
];

@Component({
  selector: 'rc-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './shell.html',
  styleUrl: './shell.scss',
})
export class Shell {
  protected readonly auth = inject(AuthService);
  protected readonly groups = computed(() =>
    GROUPS.map((group) => ({
      ...group,
      links: group.links.filter((link) => !link.scope || this.auth.hasScope(link.scope)),
    })).filter((group) => group.links.length > 0),
  );
  protected readonly initials = computed(() =>
    (this.auth.displayName() ?? '?')
      .split(/\s+/)
      .map((part) => part.charAt(0))
      .join('')
      .slice(0, 2)
      .toUpperCase(),
  );
}
