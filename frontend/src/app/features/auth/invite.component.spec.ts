import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { of, throwError } from 'rxjs';

import { AuthService } from '../../core/auth.service';
import { InviteComponent } from './invite.component';

describe('InviteComponent', () => {
  let getInvite: ReturnType<typeof vi.fn>;
  let redeemInvite: ReturnType<typeof vi.fn>;
  let login: ReturnType<typeof vi.fn>;

  async function setup(
    getInviteImpl: ReturnType<typeof vi.fn> = vi.fn(() => of({ username: 'deadlysilence' })),
    redeemImpl: ReturnType<typeof vi.fn> = vi.fn(() => of(undefined))
  ) {
    getInvite = getInviteImpl;
    redeemInvite = redeemImpl;
    login = vi.fn(() => of({ id: 2, username: 'deadlysilence' }));
    await TestBed.configureTestingModule({
      imports: [InviteComponent, TranslocoTestingModule.forRoot({ langs: { en: {} }, translocoConfig: { availableLangs: ['en'], defaultLang: 'en' } })],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { getInvite, redeemInvite, login } },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ token: 'tok-123' }) } } }
      ]
    }).compileComponents();

    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(InviteComponent);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, navigate };
  }

  function component(fixture: Awaited<ReturnType<typeof setup>>['fixture']) {
    return fixture.componentInstance as unknown as {
      username: () => string | null;
      invalid: () => boolean;
      errorMessage: () => string | null;
      form: { setValue(v: { password: string; confirmPassword: string }): void; valid: boolean; hasError(code: string): boolean };
      submit(): void;
    };
  }

  it('looks up whose account the link is for', async () => {
    const { fixture } = await setup();

    expect(getInvite).toHaveBeenCalledWith('tok-123');
    expect(component(fixture).username()).toBe('deadlysilence');
    expect(fixture.nativeElement.querySelector('form')).not.toBeNull();
  });

  it('sets the password through the link, logs in and goes to the universe', async () => {
    const { fixture, navigate } = await setup();
    const c = component(fixture);
    c.form.setValue({ password: 'my-new-password', confirmPassword: 'my-new-password' });

    c.submit();

    expect(redeemInvite).toHaveBeenCalledWith('tok-123', 'my-new-password');
    expect(login).toHaveBeenCalledWith('deadlysilence', 'my-new-password');
    expect(navigate).toHaveBeenCalledWith(['/universe']);
  });

  it('rejects too short or mismatched passwords', async () => {
    const { fixture } = await setup();
    const c = component(fixture);

    c.form.setValue({ password: 'short', confirmPassword: 'short' });
    expect(c.form.valid).toBe(false);
    c.form.setValue({ password: 'my-new-password', confirmPassword: 'other-password' });
    expect(c.form.hasError('passwordMismatch')).toBe(true);
    c.submit();

    expect(redeemInvite).not.toHaveBeenCalled();
  });

  it('shows the invalid-link message instead of the form for unknown, expired or used links', async () => {
    const { fixture } = await setup(vi.fn(() => throwError(() => ({ status: 404 }))));

    expect(component(fixture).invalid()).toBe(true);
    expect(fixture.nativeElement.querySelector('form')).toBeNull();
  });

  it('reports a link that became invalid while the page was open', async () => {
    const { fixture } = await setup(undefined, vi.fn(() => throwError(() => ({ status: 404 }))));
    const c = component(fixture);
    c.form.setValue({ password: 'my-new-password', confirmPassword: 'my-new-password' });

    c.submit();

    expect(c.errorMessage()).toBe('auth.invite.invalid');
    expect(login).not.toHaveBeenCalled();
  });
});
