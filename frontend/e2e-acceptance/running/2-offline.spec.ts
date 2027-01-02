import { expect, test, type Page } from '@playwright/test'
import { LEARNER, login } from '../../e2e/helpers'

const LESSON_TEXT = /Water moves around the Earth/i

/** Names of the server answers kept on the device. */
const keptData = (page: Page) =>
  page.evaluate(async () => {
    const paths: string[] = []
    for (const name of await caches.keys())
      if (name.startsWith('elekeza-data'))
        for (const request of await (await caches.open(name)).keys()) paths.push(new URL(request.url).pathname)
    return paths
  })

const pageIsSaved = (page: Page, path: string) =>
  page.evaluate(async (p) => Boolean(await (await caches.open('elekeza-pages-v1')).match(p)), path)

/** Signs in, opens the demo lesson and waits until it is saved. Returns the lesson's path. */
async function openLesson(page: Page): Promise<string> {
  await login(page, LEARNER.email, LEARNER.password)
  await page.getByRole('link', { name: /Continue learning/i }).first().click()
  await expect(page).toHaveURL(/\/lesson\/\d+/)
  await expect(page.getByText(LESSON_TEXT).first()).toBeVisible()
  const lesson = new URL(page.url()).pathname
  const quiz = lesson.replace('/lesson/', '/quiz/')
  await expect.poll(() => pageIsSaved(page, quiz), { timeout: 30_000 }).toBe(true)
  await expect.poll(async () => (await keptData(page)).includes(`/api/content${lesson.replace('lesson', 'lessons')}`)).toBe(true)
  // the files the pages need are saved just after the pages
  await page.waitForTimeout(3_000)
  return lesson
}

test('a lesson that was opened can be reopened with no internet', async ({ page, context }) => {
  const lesson = await openLesson(page)

  await context.setOffline(true)
  await page.reload()
  await expect(page.getByText(LESSON_TEXT).first()).toBeVisible()

  // and its practice quiz, opened for the first time with no internet
  await page.goto(lesson.replace('/lesson/', '/quiz/'))
  await expect(page.locator('button:has-text("A.")').first()).toBeVisible()
  await page.locator('button:has-text("A.")').first().click()
  await expect(page.getByText(/Saved offline — will sync when you reconnect/i).first()).toBeVisible()
})

test('a page never opened before explains itself with no internet', async ({ page, context }) => {
  await openLesson(page)
  await context.setOffline(true)
  await page.goto('/dashboard/settings')
  await expect(page.getByRole('heading', { name: 'No internet right now' })).toBeVisible()
})

test('signing out leaves nothing for the next person on a shared tablet', async ({ page, context }) => {
  const lesson = await openLesson(page)
  expect(await keptData(page)).toContain('/api/auth/me')

  await page.goto('/student-home')
  await page.getByRole('button', { name: 'Logout' }).click()
  await expect(page).toHaveURL(/login/)
  await expect.poll(() => keptData(page)).toEqual([])

  await context.setOffline(true)
  await page.goto(lesson)
  await expect(page.getByText(LESSON_TEXT)).toHaveCount(0)
  await page.waitForTimeout(3_000)
  await expect(page.getByText(LESSON_TEXT)).toHaveCount(0)
})

test('reloading after the short sign-in expires does not send the learner away', async ({ page, context }) => {
  await openLesson(page)
  await context.clearCookies({ name: 'elekeza_access' })
  await page.reload()
  await expect(page.getByText(LESSON_TEXT).first()).toBeVisible()
  await expect(page).toHaveURL(/\/lesson\//)
})
