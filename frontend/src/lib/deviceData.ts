/**
 * Learner data kept on this device for use without internet (public/sw.js).
 * Emptied at sign-in and sign-out, so the next person never sees it.
 */
const DATA_CACHE_PREFIX = 'elekeza-data';

export async function clearDeviceData(): Promise<void> {
  // Browsers offer this store only on https pages and on localhost.
  if (typeof caches === 'undefined') return;
  try {
    const names = await caches.keys();
    await Promise.all(names.filter((name) => name.startsWith(DATA_CACHE_PREFIX)).map((name) => caches.delete(name)));
  } catch {
    // the store cannot be opened, so nothing was kept
  }
}
