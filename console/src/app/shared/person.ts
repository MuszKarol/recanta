import { Pipe, PipeTransform, inject } from '@angular/core';
import { AuthService } from '../core/auth';

/** "you" for the signed-in user, a short id for everyone else. */
@Pipe({ name: 'person', pure: false })
export class PersonPipe implements PipeTransform {
  private readonly auth = inject(AuthService);

  transform(userId: string | null | undefined): string {
    if (!userId) {
      return '-';
    }
    return userId === this.auth.userId() ? 'you' : userId.slice(0, 8);
  }
}
