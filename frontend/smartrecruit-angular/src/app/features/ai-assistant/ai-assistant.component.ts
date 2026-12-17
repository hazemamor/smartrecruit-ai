import { DatePipe } from '@angular/common';
import { Component, ElementRef, OnInit, ViewChild, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { APPLICATION_LABEL } from '../../core/labels';
import { AiSource, AiStatus, ChatSession, PendingAction } from '../../core/models';
import { ApiService } from '../../core/services/api.service';
import { errorMessage } from '../../core/util';

interface UiMessage {
  role: 'USER' | 'ASSISTANT';
  content: string;
  sources?: AiSource[];
  blocked?: boolean;
  error?: boolean;
}

const SUGGESTIONS = [
  'Quelles candidatures sont en attente de revue ?',
  'Que disent nos documents RH sur le déroulement d\'un entretien ?',
  'Prépare un brouillon de rapport pour l\'une de mes offres.'
];

@Component({
  selector: 'app-ai-assistant',
  standalone: true,
  imports: [FormsModule, DatePipe, MatButtonModule, MatIconModule, MatProgressSpinnerModule, MatTooltipModule],
  template: `
    <div class="page" style="max-width:1180px">
      <header class="page-head">
        <div>
          <span class="eyebrow">OUTILS INTELLIGENTS</span>
          <h1>Assistant IA</h1>
          <p>Aide à la décision : l'assistant consulte vos données avec vos droits et ne décide jamais à votre place.</p>
        </div>
        <button mat-stroked-button (click)="newChat()"><mat-icon>add</mat-icon>Nouvelle conversation</button>
      </header>

      @if (status() && !status()!.configured) {
        <div class="notice warn" role="alert">
          <mat-icon>key_off</mat-icon>
          <div><b>Assistant non configuré.</b> Renseignez <code>LLM_API_KEY</code> (et au besoin <code>LLM_BASE_URL</code>) dans le fichier
          <code>.env</code>, puis relancez <code>docker compose up -d</code>.</div>
        </div>
      }

      @if (pending().length) {
        <section class="panel panel-pad confirm" aria-label="Actions en attente de confirmation">
          <h3><mat-icon>verified_user</mat-icon>Actions proposées par l'assistant — à confirmer</h3>
          @for (p of pending(); track p.id) {
            <div class="confirm-row">
              <div style="min-width:0">
                <b>{{ p.candidateName }}</b> · candidature #{{ p.applicationId }} → <span class="tag">{{ label(p.targetStatus) }}</span>
                @if (p.reason) { <div class="muted small">{{ p.reason }}</div> }
                <div class="muted small">Expire à {{ p.expiresAt | date:'HH:mm' }}</div>
              </div>
              <div class="row">
                <button mat-button (click)="cancel(p)">Ignorer</button>
                <button mat-flat-button color="primary" (click)="confirm(p)">Confirmer</button>
              </div>
            </div>
          }
        </section>
      }

      <div class="layout">
        <aside class="panel sessions" aria-label="Historique des conversations">
          <h3>Historique</h3>
          @for (s of sessions(); track s.id) {
            <div class="session" [class.active]="s.id === sessionId()">
              <button type="button" class="session-open" (click)="open(s)">
                <span class="s-title">{{ s.title }}</span>
                <small class="muted">{{ s.updatedAt | date:'d MMM, HH:mm' }}</small>
              </button>
              <button mat-icon-button (click)="remove(s)" matTooltip="Supprimer" aria-label="Supprimer la conversation"><mat-icon>delete_outline</mat-icon></button>
            </div>
          } @empty {
            <p class="muted small" style="padding:4px 14px">Aucune conversation.</p>
          }
        </aside>

        <section class="panel chat">
          <div class="stream" #scroller aria-live="polite">
            @if (messages().length === 0) {
              <div class="hello">
                <mat-icon>smart_toy</mat-icon>
                <h3>Comment puis-je vous aider ?</h3>
                <p class="muted">Recherche de candidatures, détail d'une offre, correspondance indicative CV/offre, questions d'entretien, questions sur vos documents RH.</p>
                <div class="chips">
                  @for (s of suggestions; track s) { <button type="button" class="suggest" (click)="send(s)">{{ s }}</button> }
                </div>
              </div>
            }
            @for (m of messages(); track $index) {
              <div class="msg" [class.user]="m.role === 'USER'" [class.bot]="m.role === 'ASSISTANT'" [class.warn]="m.blocked || m.error">
                <div class="bubble">{{ m.content }}</div>
                @if ((m.sources ?? []).length) {
                  <div class="sources"><mat-icon>menu_book</mat-icon>
                    @for (s of (m.sources ?? []); track s.documentId) { <span class="src" [matTooltip]="s.excerpt">{{ s.title }}</span> }
                  </div>
                }
              </div>
            }
            @if (sending()) {
              <div class="msg bot"><div class="bubble thinking"><mat-spinner diameter="16" />L'assistant réfléchit…</div></div>
            }
          </div>

          <form class="composer" (ngSubmit)="send()">
            <textarea name="draft" rows="2" [(ngModel)]="draft" [maxlength]="status()?.maxMessageChars ?? 2000"
              placeholder="Posez votre question… (Entrée pour envoyer, Maj+Entrée pour un retour à la ligne)"
              (keydown.enter)="onEnter($event)" [disabled]="sending() || (status() && !status()!.configured)" aria-label="Votre message"></textarea>
            <button mat-flat-button color="primary" type="submit" [disabled]="sending() || !draft.trim() || (status() && !status()!.configured)">
              <mat-icon>send</mat-icon>Envoyer
            </button>
          </form>
          <p class="muted small foot">Les réponses peuvent contenir des erreurs : vérifiez les informations importantes. Le score de matching est indicatif.</p>
        </section>
      </div>
    </div>`,
  styles: [`
    .notice { display: flex; gap: 12px; align-items: flex-start; padding: 12px 16px; border-radius: var(--r-s); margin-bottom: 18px; }
    .notice.warn { background: #fdf0dc; color: #7a4a06; }
    .notice code { background: rgba(0,0,0,.07); padding: 1px 5px; border-radius: 4px; }
    .confirm { margin-bottom: 18px; border-left: 4px solid var(--amber); }
    .confirm h3 { display: flex; align-items: center; gap: 8px; font-size: 16px; margin-bottom: 10px; }
    .confirm-row { display: flex; justify-content: space-between; gap: 12px; flex-wrap: wrap; align-items: center; padding: 10px 0; border-top: 1px solid var(--line); }
    .small { font-size: 13px; }
    .layout { display: grid; grid-template-columns: 260px minmax(0, 1fr); gap: 18px; align-items: start; }
    .sessions { padding: 14px 6px; max-height: 70vh; overflow: auto; }
    .sessions h3 { font-size: 15px; padding: 0 14px 8px; }
    .session { display: flex; align-items: center; border-radius: 10px; }
    .session.active { background: var(--brand-soft); }
    .session-open { all: unset; cursor: pointer; flex: 1; min-width: 0; padding: 8px 10px 8px 14px; display: grid; }
    .session-open:focus-visible { outline: 2px solid var(--brand-2); border-radius: 8px; }
    .s-title { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-weight: 500; }
    .chat { display: flex; flex-direction: column; min-height: 62vh; }
    .stream { flex: 1; overflow: auto; padding: 22px; display: grid; align-content: start; gap: 14px; max-height: 62vh; }
    .hello { text-align: center; padding: 28px 12px; }
    .hello mat-icon { font-size: 40px; width: 40px; height: 40px; color: var(--brand-2); }
    .chips { display: flex; gap: 10px; flex-wrap: wrap; justify-content: center; margin-top: 18px; }
    .suggest { all: unset; cursor: pointer; padding: 8px 14px; border: 1px solid var(--line); border-radius: 999px; font-size: 13.5px; background: var(--surface); }
    .suggest:hover { background: var(--brand-soft); border-color: var(--brand-2); }
    .suggest:focus-visible { outline: 2px solid var(--brand-2); }
    .msg { display: grid; gap: 6px; max-width: 86%; }
    .msg.user { justify-self: end; }
    .bubble { white-space: pre-wrap; overflow-wrap: anywhere; padding: 10px 14px; border-radius: 14px; line-height: 1.5; }
    .user .bubble { background: var(--ink); color: #fff; border-bottom-right-radius: 4px; }
    .bot .bubble { background: #eef3f6; border-bottom-left-radius: 4px; }
    .warn .bubble { background: #fbe7e9; color: #7d1f2a; }
    .thinking { display: flex; align-items: center; gap: 10px; color: var(--muted); }
    .sources { display: flex; gap: 6px; flex-wrap: wrap; align-items: center; color: var(--muted); font-size: 12.5px; }
    .sources mat-icon { font-size: 16px; width: 16px; height: 16px; }
    .src { background: var(--brand-soft); color: var(--brand); padding: 1px 8px; border-radius: 6px; }
    .composer { display: flex; gap: 10px; padding: 14px 18px 4px; border-top: 1px solid var(--line); align-items: flex-end; }
    .composer textarea { flex: 1; resize: none; border: 1px solid var(--line); border-radius: 10px; padding: 10px 12px; font: inherit; }
    .composer textarea:focus { outline: 2px solid var(--brand-2); border-color: transparent; }
    .foot { padding: 4px 18px 12px; margin: 0; }
    @media (max-width: 900px) { .layout { grid-template-columns: 1fr; } .sessions { max-height: 200px; } .msg { max-width: 96%; } }
  `]
})
export class AiAssistantComponent implements OnInit {
  private api = inject(ApiService);
  private snack = inject(MatSnackBar);
  @ViewChild('scroller') scroller?: ElementRef<HTMLElement>;

  readonly suggestions = SUGGESTIONS;
  status = signal<AiStatus | null>(null);
  sessions = signal<ChatSession[]>([]);
  sessionId = signal<number | null>(null);
  messages = signal<UiMessage[]>([]);
  pending = signal<PendingAction[]>([]);
  sending = signal(false);
  draft = '';

  ngOnInit(): void {
    this.api.aiStatus().subscribe({ next: s => this.status.set(s), error: () => this.status.set(null) });
    this.loadSessions();
    this.loadPending();
  }

  label(status: string): string { return (APPLICATION_LABEL as Record<string, string>)[status] ?? status; }

  onEnter(ev: Event): void {
    const e = ev as KeyboardEvent;
    if (!e.shiftKey) { e.preventDefault(); this.send(); }
  }

  newChat(): void { this.sessionId.set(null); this.messages.set([]); this.draft = ''; }

  open(s: ChatSession): void {
    this.sessionId.set(s.id);
    this.api.aiMessages(s.id).subscribe({
      next: list => { this.messages.set(list.map(m => ({ role: m.role, content: m.content, sources: m.sources }))); this.scrollSoon(); },
      error: e => this.snack.open(errorMessage(e), 'OK')
    });
  }

  remove(s: ChatSession): void {
    this.api.aiDeleteSession(s.id).subscribe({
      next: () => { if (this.sessionId() === s.id) this.newChat(); this.loadSessions(); },
      error: e => this.snack.open(errorMessage(e), 'OK')
    });
  }

  send(text?: string): void {
    const msg = (text ?? this.draft).trim();
    if (!msg || this.sending()) return;
    this.draft = '';
    this.messages.update(m => [...m, { role: 'USER', content: msg }]);
    this.sending.set(true);
    this.scrollSoon();
    this.api.aiChat({ sessionId: this.sessionId(), message: msg }).subscribe({
      next: r => {
        if (r.sessionId) this.sessionId.set(r.sessionId);
        this.messages.update(m => [...m, { role: 'ASSISTANT', content: r.answer, sources: r.sources, blocked: r.blocked }]);
        if (r.pendingActions?.length) this.pending.update(p => [...r.pendingActions, ...p]);
        this.sending.set(false);
        this.loadSessions();
        this.scrollSoon();
      },
      error: e => {
        this.messages.update(m => [...m, { role: 'ASSISTANT', content: errorMessage(e, 'L\'assistant est indisponible. Réessayez.'), error: true }]);
        this.sending.set(false);
        this.scrollSoon();
      }
    });
  }

  confirm(p: PendingAction): void {
    this.api.aiConfirmAction(p.id).subscribe({
      next: () => { this.pending.update(l => l.filter(x => x.id !== p.id)); this.snack.open('Changement de statut appliqué', 'OK'); },
      error: e => { this.snack.open(errorMessage(e), 'OK'); this.loadPending(); }
    });
  }

  cancel(p: PendingAction): void {
    this.api.aiCancelAction(p.id).subscribe({
      next: () => this.pending.update(l => l.filter(x => x.id !== p.id)),
      error: e => this.snack.open(errorMessage(e), 'OK')
    });
  }

  private loadSessions(): void { this.api.aiSessions().subscribe({ next: s => this.sessions.set(s), error: () => { } }); }
  private loadPending(): void { this.api.aiPendingActions().subscribe({ next: p => this.pending.set(p), error: () => { } }); }

  private scrollSoon(): void {
    setTimeout(() => { const el = this.scroller?.nativeElement; if (el) el.scrollTop = el.scrollHeight; }, 0);
  }
}
