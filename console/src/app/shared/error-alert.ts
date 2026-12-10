import { Component, input } from '@angular/core';

@Component({
  selector: 'rc-error',
  template: `
    @if (message()) {
      <div class="alert alert-danger py-2" role="alert">{{ message() }}</div>
    }
  `,
})
export class ErrorAlert {
  readonly message = input<string | null>(null);
}
