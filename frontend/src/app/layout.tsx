import type { Metadata } from 'next';
import './globals.css';
import { AppProviders } from '@/providers/AppProviders';
import { HAS_SIGNED_IN_STORAGE_KEY, ROLE_PALETTE_STORAGE_KEY, SETTINGS_STORAGE_KEY } from '@/lib/storageKeys';
import { DEFAULT_ROLE_PALETTE, ROLE_PALETTES } from '@/features/accessibility/rolePalette';

export const metadata: Metadata = {
  title: { default: 'Elekeza', template: '%s · Elekeza' },
  description: 'Where learning finds direction',
  manifest: '/manifest.json',
  appleWebApp: {
    capable: true,
    statusBarStyle: 'black-translucent',
    title: 'Elekeza',
  },
};

// Applies the saved theme before first paint so dark/calm users never see a
// light flash. Mirrors themeOnScreen() in features/accessibility/settings.
// it also restores the last role colour family (data-role) so reloads and
// public pages keep the right palette; RolePaletteSync takes over after sign-in.
const THEME_BOOTSTRAP = `try{var d=document.documentElement;var s=JSON.parse(localStorage.getItem('${SETTINGS_STORAGE_KEY}')||'{}');d.setAttribute('data-theme',s.highContrast?'dark':s.calmMode?'calm':s.lightTheme===false?'dark':'light');if(s.textSize)d.setAttribute('data-text-size',s.textSize);if(s.textSpacing)d.setAttribute('data-text-spacing',s.textSpacing);var r=localStorage.getItem('${ROLE_PALETTE_STORAGE_KEY}');if(${JSON.stringify(ROLE_PALETTES)}.indexOf(r)>-1)d.setAttribute('data-role',r);if(location.pathname==='/'&&localStorage.getItem('${HAS_SIGNED_IN_STORAGE_KEY}'))d.setAttribute('data-returning','')}catch(e){}`;

export default function RootLayout({ children }: Readonly<{ children: React.ReactNode }>) {
  return (
    <html lang="en" data-theme="light" data-role={DEFAULT_ROLE_PALETTE} suppressHydrationWarning>
      <head>
        <script dangerouslySetInnerHTML={{ __html: THEME_BOOTSTRAP }} />
      </head>
      <body className="antialiased">
        <AppProviders>{children}</AppProviders>
      </body>
    </html>
  );
}
