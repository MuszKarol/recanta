import { TestBed } from '@angular/core/testing';
import { AuthService } from '../core/auth';
import { PersonPipe } from './person';

describe('person pipe', () => {
  const me = 'ac353407-d3bb-4971-a47a-deae8916148f';

  function pipe(): PersonPipe {
    TestBed.configureTestingModule({
      providers: [{ provide: AuthService, useValue: { userId: () => me } }],
    });
    return TestBed.runInInjectionContext(() => new PersonPipe());
  }

  it('names the signed-in user and shortens other accounts only', () => {
    const p = pipe();
    expect(p.transform(me)).toBe('you');
    expect(p.transform('048c88a2-31dc-4cc8-bd12-048dba07db1d')).toBe('048c88a2');
    expect(p.transform('customer-1042')).toBe('customer-1042');
    expect(p.transform(null)).toBe('-');
  });
});
