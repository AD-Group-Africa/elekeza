import type { CapacitorConfig } from '@capacitor/cli';

// The app is a frame around the hosted website; it holds no lessons of its own.
//  - Release: set CAPACITOR_SERVER_URL to the https address when building.
//  - Test build: leave it unset. The app then opens android-shell/index.html,
//    where the tester types the address of the server.
const serverUrl = process.env.CAPACITOR_SERVER_URL;

const config: CapacitorConfig = {
  appId: 'com.elekeza.app',
  appName: 'Elekeza',
  webDir: 'android-shell',
  server: serverUrl
    ? { url: serverUrl, cleartext: false, errorPath: 'offline.html' }
    : { errorPath: 'index.html' },
};

export default config;
