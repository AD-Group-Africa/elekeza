/** The signed-in user, as returned by /api/auth/me and /api/auth/login. */
export interface User {
  /** The user's id (named learnerId by the backend for every role). */
  learnerId: number;
  email: string;
  name: string;
  role: string;
  title?: string;
  gender?: string;
  cognitiveProfiles?: string[];
  /** Tenant context for school-scoped screens (staff, import, engagement). */
  institutionId?: number;
  /** Signed in with a temporary password; only /change-password works until it is replaced. */
  mustChangePassword?: boolean;
  /** A learner whose guardian has not consented; the server refuses learning features. */
  guardianConsentRequired?: boolean;
}

export interface RegisterInput {
  email: string;
  password: string;
  name: string;
  phone?: string;
  gender?: string;
  termsAccepted: boolean;
  /** A parent, where the Family plan is on. Leave out for a learner. */
  accountType?: 'GUARDIAN';
}
