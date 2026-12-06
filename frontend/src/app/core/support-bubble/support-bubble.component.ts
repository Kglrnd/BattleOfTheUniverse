import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslocoDirective, TranslocoService } from '@jsverse/transloco';

import { MessagesApiService } from '../../features/messages/messages-api.service';
import { VersionService } from '../version.service';

/**
 * Floating "contact support" bubble (bottom right) for players: sends a support request to the
 * admins (see MessageService#sendSupportRequest), who see it highlighted in their inbox and reply
 * with a normal message. Page, app version and browser are attached automatically so a bug
 * report is actionable without asking back.
 */
@Component({
  selector: 'app-support-bubble',
  imports: [ReactiveFormsModule, TranslocoDirective],
  templateUrl: './support-bubble.component.html',
  styleUrl: './support-bubble.component.css',
  host: { '(keydown.escape)': 'close()' }
})
export class SupportBubbleComponent {
  private readonly api = inject(MessagesApiService);
  private readonly fb = inject(FormBuilder);
  private readonly router = inject(Router);
  private readonly transloco = inject(TranslocoService);
  private readonly version = toSignal(inject(VersionService).getVersion(), { initialValue: null });

  private readonly bodyInput = viewChild<ElementRef<HTMLTextAreaElement>>('bodyInput');

  protected readonly open = signal(false);
  protected readonly sending = signal(false);
  protected readonly sent = signal(false);
  protected readonly errorMessage = signal<string | null>(null);

  protected readonly form = this.fb.nonNullable.group({
    subject: ['', Validators.maxLength(100)],
    body: ['', [Validators.required, Validators.maxLength(3500)]]
  });

  toggle(): void {
    if (this.open()) {
      this.close();
      return;
    }
    this.open.set(true);
    this.sent.set(false);
    this.errorMessage.set(null);
    setTimeout(() => this.bodyInput()?.nativeElement.focus());
  }

  close(): void {
    this.open.set(false);
  }

  submit(): void {
    if (this.form.invalid || this.sending()) {
      return;
    }
    const { subject, body } = this.form.getRawValue();
    this.sending.set(true);
    this.errorMessage.set(null);
    this.api.sendSupport({ subject: subject.trim() || null, body, context: this.context() }).subscribe({
      next: () => {
        this.sending.set(false);
        this.sent.set(true);
        this.form.reset();
      },
      error: (err) => {
        this.sending.set(false);
        this.errorMessage.set(err.error?.message ?? this.transloco.translate('support.couldNotSend'));
      }
    });
  }

  private context(): string {
    const parts = [`Page: ${this.router.url}`];
    const version = this.version();
    if (version) {
      parts.push(`Version: ${version}`);
    }
    parts.push(`Browser: ${navigator.userAgent}`);
    return parts.join(' · ').slice(0, 400);
  }
}
