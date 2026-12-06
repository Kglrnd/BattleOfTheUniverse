import { TestBed } from '@angular/core/testing';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { of, throwError } from 'rxjs';

import { AuthService } from '../../core/auth.service';
import { AccountComponent } from './account.component';

describe('AccountComponent', () => {
  let changePassword: ReturnType<typeof vi.fn>;

  async function setup(changePasswordImpl: ReturnType<typeof vi.fn> = vi.fn(() => of(undefined))) {
    changePassword = changePasswordImpl;
    await TestBed.configureTestingModule({
      imports: [
        AccountComponent,
        TranslocoTestingModule.forRoot({ langs: { en: {} }, translocoConfig: { availableLangs: ['en'], defaultLang: 'en' } })
      ],
      providers: [
        {
          provide: AuthService,
          useValue: { changePassword, currentUser: () => ({ id: 1, username: 'deadlysilence', email: 'ds@example.org', role: 'PLAYER' }) }
        }
      ]
    }).compileComponents();

    const fixture = TestBed.createComponent(AccountComponent);
    fixture.detectChanges();
    return fixture;
  }

  function component(fixture: Awaited<ReturnType<typeof setup>>) {
    return fixture.componentInstance as unknown as {
      form: {
        valid: boolean;
        setValue(v: { currentPassword: string; newPassword: string; confirmPassword: string }): void;
        hasError(code: string): boolean;
        getRawValue(): { currentPassword: string; newPassword: string; confirmPassword: string };
      };
      success: () => boolean;
      errorMessage: () => string | null;
      submit(): void;
    };
  }

  it('shows the logged-in user', async () => {
    const fixture = await setup();
    expect(fixture.nativeElement.textContent).toContain('deadlysilence');
  });

  it('changes the password and resets the form on success', async () => {
    const fixture = await setup();
    const c = component(fixture);
    c.form.setValue({ currentPassword: 'old-password', newPassword: 'new-secret-456', confirmPassword: 'new-secret-456' });

    c.submit();

    expect(changePassword).toHaveBeenCalledWith('old-password', 'new-secret-456');
    expect(c.success()).toBe(true);
    expect(c.form.getRawValue().newPassword).toBe('');
  });

  it('refuses mismatched or too short new passwords without calling the backend', async () => {
    const fixture = await setup();
    const c = component(fixture);

    c.form.setValue({ currentPassword: 'old-password', newPassword: 'new-secret-456', confirmPassword: 'something-else' });
    expect(c.form.hasError('passwordMismatch')).toBe(true);
    c.submit();

    c.form.setValue({ currentPassword: 'old-password', newPassword: 'abc', confirmPassword: 'abc' });
    expect(c.form.valid).toBe(false);
    c.submit();

    expect(changePassword).not.toHaveBeenCalled();
  });

  it('reports a wrong current password distinctly', async () => {
    const fixture = await setup(vi.fn(() => throwError(() => ({ status: 400, error: { message: 'Current password is incorrect' } }))));
    const c = component(fixture);
    c.form.setValue({ currentPassword: 'wrong', newPassword: 'new-secret-456', confirmPassword: 'new-secret-456' });

    c.submit();

    expect(c.errorMessage()).toBe('account.wrongCurrentPassword');
    expect(c.success()).toBe(false);
  });

  it('falls back to a generic error for other failures', async () => {
    const fixture = await setup(vi.fn(() => throwError(() => ({ status: 500 }))));
    const c = component(fixture);
    c.form.setValue({ currentPassword: 'old-password', newPassword: 'new-secret-456', confirmPassword: 'new-secret-456' });

    c.submit();

    expect(c.errorMessage()).toBe('account.couldNotChange');
  });
});
