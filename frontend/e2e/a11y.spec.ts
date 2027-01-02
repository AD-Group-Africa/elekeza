import AxeBuilder from '@axe-core/playwright'
import { test, expect } from '@playwright/test'
import { LEARNER, TEACHER, GUARDIAN, login } from './helpers'

/**
 * Accessibility gate — axe-core (WCAG 2.1 AA ruleset) on the critical
 * authenticated surfaces, per role. These complement the manual keyboard /
 * screen-reader checks documented in docs/ACCESSIBILITY.md; they are the
 * automated floor, not the whole claim.
 */

async function scan(page: import('@playwright/test').Page) {
  const results = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
    .analyze()
  // 'incomplete' needs human judgement and is reported separately; failures
  // are hard gate violations.
  return { violations: results.violations, incomplete: results.incomplete }
}

test.describe('learner surfaces (WCAG 2.1 AA, automated)', () => {
  test('login page', async ({ page }) => {
    await page.goto('/login')
    const { violations } = await scan(page)
    expect(violations, JSON.stringify(violations.map((v) => ({ id: v.id, nodes: v.nodes.slice(0, 3).map((n) => n.target) })), null, 2)).toEqual([])
  })

  test('learner home', async ({ page }) => {
    await login(page, LEARNER.email, LEARNER.password)
    await expect(page).toHaveURL(/student-home/)
    await page.waitForLoadState('networkidle').catch(() => {})
    const { violations } = await scan(page)
    expect(violations, JSON.stringify(violations.map((v) => ({ id: v.id, nodes: v.nodes.slice(0, 3).map((n) => n.target) })), null, 2)).toEqual([])
  })

  test('progress page (mastery: what to do next)', async ({ page }) => {
    await login(page, LEARNER.email, LEARNER.password)
    await page.goto('/progress')
    await expect(page.getByRole('heading', { name: 'My Progress' })).toBeVisible()
    await page.waitForLoadState('networkidle').catch(() => {})
    const { violations } = await scan(page)
    expect(violations, JSON.stringify(violations.map((v) => ({ id: v.id, nodes: v.nodes.slice(0, 3).map((n) => n.target) })), null, 2)).toEqual([])
  })

  test('learner preferences page', async ({ page }) => {
    await login(page, LEARNER.email, LEARNER.password)
    await page.goto('/learner/preferences')
    await expect(page.getByRole('heading', { name: 'Make lessons work for you' })).toBeVisible()
    await page.waitForLoadState('networkidle').catch(() => {})
    const { violations } = await scan(page)
    expect(violations, JSON.stringify(violations.map((v) => ({ id: v.id, nodes: v.nodes.slice(0, 3).map((n) => n.target) })), null, 2)).toEqual([])
  })

  test('lesson and quiz pages', async ({ page }) => {
    await login(page, LEARNER.email, LEARNER.password)
    await page.goto('/student-lessons')
    const href = await page.locator('main a[href^="/lesson/"]').first().getAttribute('href')
    for (const path of [href!, href!.replace('/lesson/', '/quiz/')]) {
      await page.goto(path)
      await page.waitForLoadState('networkidle').catch(() => {})
      const { violations } = await scan(page)
      expect(violations, `${path} ${JSON.stringify(violations.map((v) => ({ id: v.id, nodes: v.nodes.slice(0, 3).map((n) => n.target) })), null, 2)}`).toEqual([])
    }
  })

  test('settings page, every section open', async ({ page }) => {
    await login(page, LEARNER.email, LEARNER.password)
    await page.goto('/dashboard/settings')
    for (const section of ['Reading', 'Appearance', 'Lessons and quizzes', 'Focus']) {
      await page.getByRole('button', { name: new RegExp(section) }).click()
    }
    const { violations } = await scan(page)
    expect(violations, JSON.stringify(violations.map((v) => ({ id: v.id, nodes: v.nodes.slice(0, 3).map((n) => n.target) })), null, 2)).toEqual([])
  })

  test('exams page', async ({ page }) => {
    await login(page, LEARNER.email, LEARNER.password)
    await page.goto('/student-exams')
    await expect(page.getByRole('heading', { name: 'My Exams' })).toBeVisible()
    await page.waitForLoadState('networkidle').catch(() => {})
    const { violations } = await scan(page)
    expect(violations, JSON.stringify(violations.map((v) => ({ id: v.id, nodes: v.nodes.slice(0, 3).map((n) => n.target) })), null, 2)).toEqual([])
  })
})

test.describe('teacher + guardian surfaces (WCAG 2.1 AA, automated)', () => {
  test('teacher students page', async ({ page }) => {
    await login(page, TEACHER.email, TEACHER.password)
    await page.goto('/teacher/students')
    await expect(page.getByRole('table')).toBeVisible()
    await page.waitForLoadState('networkidle').catch(() => {})
    const { violations } = await scan(page)
    expect(violations, JSON.stringify(violations.map((v) => ({ id: v.id, nodes: v.nodes.slice(0, 3).map((n) => n.target) })), null, 2)).toEqual([])
  })

  test('guardian dashboard', async ({ page }) => {
    await login(page, GUARDIAN.email, GUARDIAN.password)
    await expect(page).toHaveURL(/guardian/)
    await page.waitForLoadState('networkidle').catch(() => {})
    const { violations } = await scan(page)
    expect(violations, JSON.stringify(violations.map((v) => ({ id: v.id, nodes: v.nodes.slice(0, 3).map((n) => n.target) })), null, 2)).toEqual([])
  })
})

test('the dyslexia font and wide spacing work, and the learner can change both', async ({ page }) => {
  await login(page, LEARNER.email, LEARNER.password)
  // Other tests share this learner, so start from the settings dyslexia support gives (settings.test.ts checks those).
  await page.evaluate(async () => {
    const { token } = await (await fetch('/api/auth/csrf')).json()
    const { learnerId } = await (await fetch('/api/auth/me')).json()
    const res = await fetch(`/api/accessibility-profiles/${learnerId}`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': token },
      body: JSON.stringify({ settings: { readableFont: true, textSpacing: 'wide' } }),
    })
    if (!res.ok) throw new Error(`settings: ${res.status}`)
  })
  await page.goto('/student-lessons')
  const href = await page.locator('main a[href^="/lesson/"]').first().getAttribute('href')
  const look = async () => {
    await page.goto(href!)
    const text = page.locator('main .whitespace-pre-line').first()
    await expect(text).toBeVisible()
    return text.evaluate(async (el) => {
      await document.fonts.ready
      const s = getComputedStyle(el)
      const overflow = document.documentElement.scrollWidth - window.innerWidth
      return { loaded: document.fonts.check('16px OpenDyslexic'), font: s.fontFamily, letters: parseFloat(s.letterSpacing), overflow }
    })
  }
  await expect(page.locator('html')).toHaveAttribute('data-text-spacing', 'wide')
  const wide = await look()
  expect(wide.font).toContain('OpenDyslexic')
  expect(wide.loaded).toBe(true)

  await page.goto('/dashboard/settings')
  await page.getByRole('button', { name: /Reading/ }).click()
  await page.getByRole('button', { name: 'Wider', exact: true }).click()
  await expect(page.locator('html')).toHaveAttribute('data-text-spacing', 'wider')
  await page.setViewportSize({ width: 390, height: 844 })
  const wider = await look()
  expect(wider.letters).toBeGreaterThan(wide.letters)
  expect(wider.overflow).toBeLessThanOrEqual(0)

  const saved = page.waitForResponse((r) => Boolean(r.request().postData()?.includes('"readableFont":false')))
  await page.getByRole('button', { name: 'Easy-read font: on' }).click()
  expect((await saved).ok()).toBe(true)
  await page.evaluate(() => localStorage.clear()) // only the account remembers it now
  await page.goto(href!)
  await expect(page.getByRole('button', { name: 'Easy-read font: off' })).toBeVisible()
  await expect(page.locator('html')).toHaveAttribute('data-text-spacing', 'wider')
  const text = page.locator('main .whitespace-pre-line').first()
  expect(await text.evaluate((el) => parseFloat(getComputedStyle(el).letterSpacing))).toBeGreaterThan(0)
  await expect(page.locator('body')).not.toHaveClass(/a11y-readable-font/)
})
