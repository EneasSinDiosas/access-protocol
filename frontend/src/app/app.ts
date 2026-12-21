import { Component, inject, OnInit, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import {
  Campaign,
  Difficulty,
  GameApi,
  GameProgress,
  GameSession,
  PrivateSession
} from './game/game-api';

@Component({
  selector: 'app-root',
  standalone: true,
  templateUrl: './app.html',
  styleUrl: './app.scss'
})
export class App implements OnInit {
  private readonly api = inject(GameApi);

  readonly campaigns = signal<Campaign[]>([]);
  readonly privateSessions = signal<PrivateSession[]>([]);
  readonly invitation = signal<string | null>(null);
  readonly selectedCampaign = signal('');
  readonly playerAlias = signal('');
  readonly difficulty = signal<Difficulty>('NORMAL');

  readonly session = signal<GameSession | null>(null);
  readonly progress = signal<GameProgress | null>(null);
  readonly busy = signal(false);
  readonly error = signal('');

  ngOnInit(): void {
    const fragment = new URLSearchParams(
      window.location.hash.slice(1)
    );

    this.invitation.set(fragment.get('invite'));

    void this.loadLobby();
  }

  async loadLobby(): Promise<void> {
    await this.execute(async () => {
      const invitation = this.invitation();

      if (invitation) {
        this.privateSessions.set(
          await this.api.listPrivateSessions(invitation)
        );
        return;
      }

      const campaigns = await this.api.listCampaigns();

      this.campaigns.set(campaigns);
      this.selectedCampaign.set(campaigns[0]?.slug ?? '');
    });
  }

  async startSession(): Promise<void> {
    await this.execute(async () => {
      const invitation = this.invitation();
      const alias = this.playerAlias().trim();

      const session = invitation
        ? await this.api.startPrivateSession(
            invitation,
            alias || null,
            this.difficulty()
          )
        : await this.api.startPublicSession(
            this.selectedCampaign(),
            alias,
            this.difficulty()
          );

      this.session.set(session);
      this.progress.set(await this.api.initialize(session));
    });
  }

  async resumeSession(sessionId: string): Promise<void> {
    const invitation = this.invitation();

    if (!invitation) {
      return;
    }

    await this.execute(async () => {
      const session = await this.api.resumePrivateSession(
        invitation,
        sessionId
      );

      this.session.set(session);
      this.progress.set(await this.api.initialize(session));
    });
  }

  async retryInitialization(): Promise<void> {
    const session = this.session();

    if (!session) {
      return;
    }

    await this.execute(async () => {
      this.progress.set(await this.api.initialize(session));
    });
  }

  setDifficulty(value: string): void {
    if (
      value === 'EASY' ||
      value === 'NORMAL' ||
      value === 'HARD'
    ) {
      this.difficulty.set(value);
    }
  }

  private async execute(
    operation: () => Promise<void>
  ): Promise<void> {
    if (this.busy()) {
      return;
    }

    this.busy.set(true);
    this.error.set('');

    try {
      await operation();
    } catch (error: unknown) {
      if (error instanceof HttpErrorResponse && error.status === 0) {
        this.error.set('No se puede conectar con el servidor.');
      } else {
        this.error.set('No se ha podido completar la operación.');
      }
    } finally {
      this.busy.set(false);
    }
  }
}
