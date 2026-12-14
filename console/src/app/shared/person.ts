import { Pipe, PipeTransform, inject } from '@angular/core';
import { AuthService } from '../core/auth';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** "you" for the signed-in user, a short id for other accounts, anything else as it is. */
@Pipe({ name: 'person', pure: false })
export class PersonPipe implements PipeTransform {
  private readonly auth = inject(AuthService);

  transform(userId: string | null | undefined): string {
    if (!userId) {
      return '-';
    }
    if (userId === this.auth.userId()) {
      return 'you';
    }
    return UUID.test(userId) ? userId.slice(0, 8) : userId;
  }
}
