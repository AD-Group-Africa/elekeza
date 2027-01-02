import { apiClient } from '@/lib/api';
import type { SavedSettings } from './settings';

export const accessibilityApi = {
  /** The settings someone chose for this account, and the style its starting settings come from. */
  getProfile: (userId: number) =>
    apiClient
      .get<{ settings?: SavedSettings; supportStyle?: string; mayChooseSupport?: boolean }>(
        `/accessibility-profiles/${userId}`,
      )
      .then((r) => ({
        saved: r.data?.settings ?? {},
        supportStyle: r.data?.supportStyle,
        mayChooseSupport: r.data?.mayChooseSupport,
      })),
  /** Saves these settings only; the others stay as they were. */
  saveProfile: async (userId: number, settings: SavedSettings) => {
    await apiClient.put(`/accessibility-profiles/${userId}`, { settings });
    // Usage statistics only: a failure here must not look like a failed save.
    await apiClient
      .post('/engagement/events', { eventType: 'A11Y_SETTING_CHANGED', refType: 'A11Y' })
      .catch(() => undefined);
  },
};

export const accessibilityKeys = {
  profile: (userId: number) => ['accessibility', 'profile', userId] as const,
};
