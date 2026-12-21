import { HttpClient, HttpHeaders } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../environment/environment';

export type Difficulty = 'EASY' | 'NORMAL' | 'HARD';

export type SessionStatus =
  | 'IN_PROGRESS'
  | 'COMPLETED'
  | 'ABANDONED';

export interface Campaign {
  slug: string;
  name: string;
  themeKey: string;
  generationMode: 'PROCEDURAL';
}

export interface GameSession {
  sessionId: string;
  token: string;
  accessExpiresAt: string;
}

export interface PrivateSession {
  sessionId: string;
  playerAlias: string | null;
  difficulty: Difficulty;
  status: SessionStatus;
  lastActivityAt: string;
}

export interface ActivePhase {
  instanceId: string;
  puzzleType: string;
  puzzlePosition: number;
  phaseNumber: number;
  phaseCount: number;
  failedAttempts: number;
  availableHintLevel: number;
  puzzlePayload: Record<string, unknown>;
}

export interface UnlockedReward {
  puzzlePosition: number;
  digit: number;
}

export interface GameProgress {
  sessionId: string;
  campaignName: string;
  themeKey: string;
  difficulty: Difficulty;
  status: SessionStatus;
  completedPhases: number;
  totalPhases: number;
  activePhase: ActivePhase | null;
  rewards: UnlockedReward[];
}

@Injectable({ providedIn: 'root' })
export class GameApi {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = environment.apiUrl;

  listCampaigns(): Promise<Campaign[]> {
    return firstValueFrom(
      this.http.get<Campaign[]>(`${this.baseUrl}/campaigns`)
    );
  }

  startPublicSession(
    campaignSlug: string,
    playerAlias: string,
    difficulty: Difficulty
  ): Promise<GameSession> {
    return firstValueFrom(
      this.http.post<GameSession>(
        `${this.baseUrl}/sessions/public`,
        { campaignSlug, playerAlias, difficulty }
      )
    );
  }

  startPrivateSession(
    invitationToken: string,
    playerAlias: string | null,
    difficulty: Difficulty
  ): Promise<GameSession> {
    return firstValueFrom(
      this.http.post<GameSession>(
        `${this.baseUrl}/sessions/private`,
        { playerAlias, difficulty },
        { headers: this.authorization(invitationToken) }
      )
    );
  }

  listPrivateSessions(
    invitationToken: string
  ): Promise<PrivateSession[]> {
    return firstValueFrom(
      this.http.get<PrivateSession[]>(
        `${this.baseUrl}/sessions/private`,
        { headers: this.authorization(invitationToken) }
      )
    );
  }

  resumePrivateSession(
    invitationToken: string,
    sessionId: string
  ): Promise<GameSession> {
    return firstValueFrom(
      this.http.post<GameSession>(
        `${this.baseUrl}/sessions/private/${sessionId}/resume`,
        null,
        { headers: this.authorization(invitationToken) }
      )
    );
  }

  initialize(session: GameSession): Promise<GameProgress> {
    return firstValueFrom(
      this.http.post<GameProgress>(
        `${this.baseUrl}/sessions/${session.sessionId}/initialize`,
        null,
        { headers: this.authorization(session.token) }
      )
    );
  }

  private authorization(token: string): HttpHeaders {
    return new HttpHeaders({
      Authorization: `Bearer ${token}`
    });
  }
}
