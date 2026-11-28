export type Role = 'LEARNER' | 'ADMIN';

export interface UserSummary {
  readonly id: string;
  readonly username: string;
  readonly email: string;
  readonly roles: readonly Role[];
}

export interface LoginResult {
  readonly accessToken: string;
  readonly tokenType: string;
  readonly expiresAt: string;
  readonly user: UserSummary;
}

export interface Session {
  readonly accessToken: string;
  readonly expiresAt: string;
  readonly user: UserSummary;
}
