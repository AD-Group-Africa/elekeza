const API_BASE = process.env.NEXT_PUBLIC_API_URL ?? 'http://localhost:8085';

// The Playwright E2E suite and the live preview both run `next dev` on this
// machine. A single `.next` dir means whichever server boots second refuses
// to start (lock). A distinct distDir per context decouples them.
const distDir = process.env.NEXT_DIST_DIR ?? '.next';

if (process.env.NODE_ENV === 'production' && !process.env.NEXT_PUBLIC_API_URL) {
  throw new Error('NEXT_PUBLIC_API_URL must be set when building for production');
}

const nextConfig = {
  distDir,
  turbopack: {},
  // Hide the Next.js dev-tools badge (the floating "N" bottom-left). It is
  // developer-only chrome that leaks into E2E screenshots and manual demos.
  devIndicators: false as const,
  // LAN origin used for device testing during development only.
  allowedDevOrigins: ['192.168.1.25'],
  rewrites: async () => [
    { source: '/api/:path*', destination: `${API_BASE}/api/:path*` }
  ],
  // Retired pages: keep old links and bookmarks working.
  redirects: async () => [
    { source: '/dashboard', destination: '/', permanent: false },
    { source: '/dashboard/history', destination: '/progress', permanent: false },
    { source: '/document/:id', destination: '/lesson/:id', permanent: false },
    { source: '/upload', destination: '/teacher/content', permanent: false },
    { source: '/guardian/settings', destination: '/dashboard/settings', permanent: false },
    { source: '/not-found', destination: '/', permanent: false },
  ],
  // Allow images from any https source (school logos etc)
  images: {
    remotePatterns: [{ protocol: 'https' as const, hostname: '**' as const }]
  }
};

export default nextConfig;
