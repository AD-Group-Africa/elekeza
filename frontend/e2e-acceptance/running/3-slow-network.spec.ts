import { expect, test } from '@playwright/test'
import { LEARNER, login } from '../../e2e/helpers'

const NETWORKS = [
  { name: '3G', kbps: 750, delayMs: 100, homeWithinS: 45 },
  { name: '2G', kbps: 250, delayMs: 300, homeWithinS: 120 },
]

for (const network of NETWORKS) {
  test(`a learner can sign in and read a lesson on ${network.name}`, async ({ browser }) => {
    // First visit with nothing saved, which is the slowest case.
    const context = await browser.newContext({ serviceWorkers: 'block' })
    const page = await context.newPage()
    const cdp = await context.newCDPSession(page)
    let bytes = 0
    cdp.on('Network.loadingFinished', (e) => (bytes += e.encodedDataLength))
    await cdp.send('Network.enable')
    await cdp.send('Network.emulateNetworkConditions', {
      offline: false,
      latency: network.delayMs,
      downloadThroughput: (network.kbps * 1000) / 8,
      uploadThroughput: (network.kbps * 1000) / 8,
    })
    page.setDefaultTimeout(180_000)
    page.setDefaultNavigationTimeout(180_000)

    const report = (what: string, since: number) =>
      console.log(`[${network.name}] ${what}: ${((Date.now() - since) / 1000).toFixed(1)}s, ${Math.round(bytes / 1024)} KB so far`)

    let start = Date.now()
    const began = start
    await page.goto('/login', { waitUntil: 'domcontentloaded' })
    await expect(page.getByPlaceholder('Enter your email')).toBeVisible({ timeout: 120_000 })
    report('sign-in page', start)

    start = Date.now()
    await login(page, LEARNER.email, LEARNER.password)
    const lesson = page.getByRole('link', { name: /Continue learning/i }).first()
    await expect(lesson).toBeVisible({ timeout: 120_000 })
    report('signed in, home page', start)
    expect((Date.now() - began) / 1000).toBeLessThan(network.homeWithinS)

    start = Date.now()
    await lesson.click()
    await expect(page.getByText(/Water moves around the Earth/i).first()).toBeVisible({ timeout: 120_000 })
    report('lesson', start)
    await context.close()
  })
}
