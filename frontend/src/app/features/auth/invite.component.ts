import { Component, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslocoDirective, TranslocoService } from '@jsverse/transloco';
import { switchMap } from 'rxjs';

import { AuthService } from '../../core/auth.service';
import { MAX_PASSWORD_LENGTH, MIN_PASSWORD_LENGTH } from '../../core/password-policy';

function passwordsMatch(group: AbstractControl): ValidationErrors | null {
  const password = group.get('password')?.value;
  const confirmPassword = group.get('confirmPassword')?.value;
  return password && confirmPassword && password !== confirmPassword ? { passwordMismatch: true } : null;
}

/**
 * Target of a one-time invite link (/invite/:token): shows whose account it is, lets the owner set
 * their password, then logs them straight in. Used for handing out closed-beta accounts and as an
 * admin-issued password reset.
 */
@Component({
  selector: 'app-invite',
  imports: [ReactiveFormsModule, RouterLink, TranslocoDirective],
  templateUrl: './invite.component.html',
  styleUrl: './auth-form.css'
})
export class InviteComponent {
  private readonly auth = inject(AuthService);
  private readonly fb = inject(FormBuilder);
  private readonly router = inject(Router);
  private readonly transloco = inject(TranslocoService);
  private readonly token = inject(ActivatedRoute).snapshot.paramMap.get('token') ?? '';

  private readonly inviteResource = rxResource({ stream: () => this.auth.getInvite(this.token) });
  /** null while loading or when the link is invalid; check {@link invalid} to tell those apart. */
  protected readonly username = () => (this.inviteResource.error() ? null : (this.inviteResource.value()?.username ?? null));
  protected readonly invalid = () => !!this.inviteResource.error();
  protected readonly loading = this.inviteResource.isLoading;

  protected readonly minLength = MIN_PASSWORD_LENGTH;
  protected readonly submitting = signal(false);
  protected readonly errorMessage = signal<string | null>(null);

  protected readonly form = this.fb.nonNullable.group(
    {
      password: ['', [Validators.required, Validators.minLength(MIN_PASSWORD_LENGTH), Validators.maxLength(MAX_PASSWORD_LENGTH)]],
      confirmPassword: ['', Validators.required]
    },
    { validators: passwordsMatch }
  );

  submit(): void {
    const username = this.username();
    if (!username || this.form.invalid || this.submitting()) {
      return;
    }
    const { password } = this.form.getRawValue();
    this.submitting.set(true);
    this.errorMessage.set(null);
    this.auth
      .redeemInvite(this.token, password)
      .pipe(switchMap(() => this.auth.login(username, password)))
      .subscribe({
        next: () => {
          this.submitting.set(false);
          this.router.navigate(['/universe']);
        },
        error: (err) => {
          this.submitting.set(false);
          this.errorMessage.set(this.transloco.translate(err?.status === 404 ? 'auth.invite.invalid' : 'auth.invite.failed'));
        }
      });
  }
}
