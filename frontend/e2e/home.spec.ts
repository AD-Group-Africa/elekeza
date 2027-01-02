import { expect, test } from '@playwright/test'
import AxeBuilder from '@axe-core/playwright'
import { LEARNER, login } from './helpers'

test('a visitor can try the sample lesson, and every look is accessible', async ({ page }) => {
  const problems = async () => {
    const { violations } = await new AxeBuilder({ page }).analyze()
    return violations.filter((v) => v.impact === 'serious' || v.impact === 'critical').map((v) => `${v.id}: ${v.nodes[0]?.html}`)
  }
  await page.goto('/')
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
  await expect(page.getByRole('link', { name: 'Register your school' }).first()).toHaveAttribute('href', '/school/onboarding')
  await expect(page.getByRole('link', { name: 'Sign in' }).first()).toHaveAttribute('href', '/login')

  const lesson = page.getByRole('region', { name: 'Sample lesson' })
  for (const look of ['Standard', 'Clear letters', 'Calm screen', 'Small steps']) {
    await page.getByRole('button', { name: look }).click()
    await expect(page.getByRole('button', { name: look })).toHaveAttribute('aria-pressed', 'true')
    expect(await problems(), look).toEqual([])
  }
  await expect(lesson.getByText('Roots drink water from the soil.')).toBeVisible()
  await lesson.getByRole('button', { name: 'Next' }).click()
  await expect(lesson.getByText('The stem carries the water up.')).toBeVisible()

  for (const theme of ['dark', 'calm']) {
    await page.evaluate((t) => document.documentElement.setAttribute('data-theme', t), theme)
    expect(await problems(), theme).toEqual([])
  }
  for (const width of [360, 768, 1280]) {
    await page.setViewportSize({ width, height: 800 })
    expect(await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth), `${width}px`).toBeLessThanOrEqual(0)
  }
})

test('a signed-in learner goes from the front page to their own home', async ({ page }) => {
  await login(page, LEARNER.email, LEARNER.password)
  await page.goto('/')
  await expect(page).toHaveURL(/\/student-home/)
})
