import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { MessageView, SendMessageRequest, SupportRequest, UnreadCountView } from '../../core/models';

@Injectable({ providedIn: 'root' })
export class MessagesApiService {
  private readonly http = inject(HttpClient);

  inbox(): Observable<MessageView[]> {
    return this.http.get<MessageView[]>('/api/messages/inbox');
  }

  sent(): Observable<MessageView[]> {
    return this.http.get<MessageView[]>('/api/messages/sent');
  }

  unreadCount(): Observable<UnreadCountView> {
    return this.http.get<UnreadCountView>('/api/messages/unread-count');
  }

  send(request: SendMessageRequest): Observable<MessageView> {
    return this.http.post<MessageView>('/api/messages', request);
  }

  /** Sends a support request to the admins (see the support bubble). */
  sendSupport(request: SupportRequest): Observable<void> {
    return this.http.post<void>('/api/messages/support', request);
  }

  markRead(id: number): Observable<MessageView> {
    return this.http.post<MessageView>(`/api/messages/${id}/read`, null);
  }
}
