import { expect, test } from '@playwright/test'
import AxeBuilder from '@axe-core/playwright'
import { ADMIN, SCHOOL_ADMIN, login } from './helpers'

/** Plans paid with M-Pesa in practice mode, from the payer's screen to the receipt. */

async function noSeriousProblems(page: import('@playwright/test').Page, where: string) {
  const { violations } = await new AxeBuilder({ page }).analyze()
  const serious = violations.filter((v) => v.impact === 'serious' || v.impact === 'critical')
  expect(serious.map((v) => `${v.id}: ${v.nodes[0]?.html}`), where).toEqual([])
}

/** A small picture in the log, for reviewers who cannot download the test files. */
async function shot(page: import('@playwright/test').Page, name: string) {
  const picture = await page.screenshot({ type: 'jpeg', quality: 45, scale: 'css', fullPage: true })
  console.log(`SHOT ${name} ${picture.toString('base64')}`)
}

test('a school pays for a term and gets a receipt', async ({ page }) => {
  await login(page, SCHOOL_ADMIN.email, SCHOOL_ADMIN.password)
  await page.goto('/school/payment')
  await expect(page.getByRole('heading', { name: 'Small school' })).toBeVisible()
  await noSeriousProblems(page, 'subscription page')
  await shot(page, 'subscription')

  await page.getByRole('button', { name: /Pay KES 18,000/ }).click()
  await expect(page.getByText('Enter a Safaricom number')).toBeVisible()
  await page.getByLabel('M-Pesa phone number').fill('0712 345 678')
  await page.getByRole('button', { name: /Pay KES 18,000/ }).click()
  await page.getByRole('button', { name: 'Pretend the payment went through' }).click()

  await expect(page.getByText(/Payment received/)).toBeVisible()
  await expect(page.getByText(/^Paid until/)).toBeVisible()
  await page.getByRole('button', { name: /^Receipt/ }).first().click()
  await expect(page.getByRole('dialog')).toContainText('KES 18,000')
})

test('a parent signs up, adds a child and pays, and the child starts a lesson', async ({ page }) => {
  const stamp = Date.now()
  const title = `Home lesson ${stamp}`

  // Elekeza's own team writes a lesson and puts it in the home library.
  await login(page, ADMIN.email, ADMIN.password)
  await page.evaluate(async (lessonTitle) => {
    const edited = {
      title: lessonTitle,
      sections: [{ heading: 'Seeds', body: 'Seeds need water, air and warmth to grow.' }],
      questions: [{ text: 'What do seeds need?', options: ['Water', 'Sand'], correct: 0 }],
    }
    await fetch('/api/auth/csrf')
    const token = decodeURIComponent(document.cookie.match(/XSRF-TOKEN=([^;]+)/)![1])
    const send = async (method: string, path: string, body: unknown) => {
      const headers = { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': token }
      const response = await fetch(path, { method, headers, body: JSON.stringify(body) })
      if (!response.ok) throw new Error(`${path}: ${response.status}`)
      return response.json()
    }
    const text = edited.sections[0].body
    const { lessonId } = await send('POST', '/api/content/upload/text', { title: lessonTitle, text })
    await send('PUT', `/api/content/lessons/${lessonId}/edit`, edited)
  }, title)
  await page.goto('/super-admin/billing')
  await expect(page.getByRole('checkbox', { name: title })).toBeDisabled()
  await page.getByRole('link', { name: `Check this lesson first: ${title}` }).click()
  await page.getByTestId('lesson-review').click()
  await expect(page.getByText('You have checked this lesson. It is ready to assign.')).toBeVisible()
  await page.goto('/super-admin/billing')
  await page.getByRole('checkbox', { name: title }).click()
  await expect(page.getByRole('checkbox', { name: title })).toBeChecked()
  await noSeriousProblems(page, 'plans and payments page')
  await shot(page, 'admin')

  await page.context().clearCookies()
  await page.goto('/register')
  await page.getByLabel('A parent').check()
  await page.getByLabel('Full name').fill('Wanjiru Parent')
  await page.getByLabel('Email').fill(`parent-${stamp}@example.com`)
  await page.locator('#reg-password').fill('parent1234')
  await page.getByLabel(/I accept the Terms/).check()
  await page.getByRole('button', { name: 'Register' }).click()
  await expect(page).toHaveURL(/\/guardian\/plan/)

  await page.locator('#child-name').fill('Baraka')
  await page.locator('#child-password').fill('child1234')
  await page.getByLabel(/I agree: Elekeza may process my child/).check()
  await noSeriousProblems(page, 'family plan page')
  await page.getByRole('button', { name: 'Add my child' }).click()
  const notice = page.getByText(/can now sign in with/)
  await expect(notice).toBeVisible()
  const signInName = (await notice.locator('strong').textContent())!

  await page.setViewportSize({ width: 390, height: 844 })
  await shot(page, 'family')
  await page.getByLabel('M-Pesa phone number').fill('0712345678')
  await page.getByRole('button', { name: /Pay KES 300/ }).click()
  await page.getByRole('button', { name: 'Pretend the payment went through' }).click()
  await expect(page.getByText(/Payment received/)).toBeVisible()

  // The parent sets up the child's learning support, without a school.
  await page.getByRole('link', { name: 'See progress or change learning support for Baraka' }).click()
  await page.getByLabel('What support does your child need?').selectOption('DYSLEXIA')
  const font = page.getByRole('switch', { name: 'Easy-read font' })
  await expect(font).toBeChecked()
  await expect(page.getByLabel('Text spacing')).toHaveValue('wide')
  await page.getByLabel('Text spacing').selectOption('wider')
  await expect(page.getByLabel('Text spacing')).toBeEnabled()
  await font.click()
  await expect(font).toBeEnabled()
  await expect(font).not.toBeChecked()
  await noSeriousProblems(page, "parent's learning support page")
  await shot(page, 'home-support')

  await page.waitForLoadState('networkidle').catch(() => {})
  await page.context().clearCookies()
  await login(page, signInName, 'child1234')
  // The child's screen follows the parent's choice, and setup does not ask the child about support.
  await expect(page.locator('html')).toHaveAttribute('data-text-spacing', 'wider')
  await expect(page.locator('body')).not.toHaveClass(/a11y-readable-font/)
  await page.goto('/onboarding/profile')
  await page.getByRole('button', { name: 'Next' }).click()
  await expect(page.getByText(/Your parent or teacher looks after your learning support/)).toBeVisible()
  await expect(page.getByRole('radio')).toHaveCount(0)
  await page.goto('/student-lessons')
  await page.getByRole('button', { name: `Start ${title}` }).click()
  await expect(page).toHaveURL(/\/lesson\/\d+/)
  await expect(page.getByText(/Seeds need water/).first()).toBeVisible()
})
