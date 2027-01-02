import { expect, type Browser, type Page } from '@playwright/test'
import { GUARDIAN, LEARNER, TEACHER, login } from '../e2e/helpers'

/** What each person's screens are built from, read as that person. */
export interface Numbers {
  finished: number
  average: number
}

const LEARNER_NAME = 'Juma Ali'

function read<T>(page: Page, url: string): Promise<T> {
  return page.evaluate(async (address) => {
    const response = await fetch(address)
    if (!response.ok) throw new Error(`${address}: ${response.status}`)
    return response.json()
  }, url)
}

/** A new browser each time: nothing can come from an earlier visit. */
async function as<T>(browser: Browser, who: { email: string; password: string }, look: (page: Page) => Promise<T>) {
  const context = await browser.newContext()
  try {
    const page = await context.newPage()
    await login(page, who.email, who.password)
    return await look(page)
  } finally {
    await context.close()
  }
}

/** The demo learner's numbers as the learner, the teacher and the guardian see them. */
export async function numbersEverywhere(browser: Browser) {
  const learner = await as(browser, LEARNER, async (page): Promise<Numbers> => {
    const d = await read<{ completedLessons: number; averageScore: number }>(page, '/api/progress/dashboard')
    await page.goto('/progress')
    await expect(page.getByText('Lessons completed')).toBeVisible()
    await expect(page.getByText(`${Math.round(d.averageScore)}%`).first()).toBeVisible()
    return { finished: d.completedLessons, average: d.averageScore }
  })
  const teacher = await as(browser, TEACHER, async (page): Promise<Numbers> => {
    const all = await read<Array<{ studentName: string; completedLessons: number; averageScore: number }>>(
      page,
      '/api/teacher/student/progress',
    )
    const row = all.find((s) => s.studentName === LEARNER_NAME)!
    await page.goto('/teacher/progress')
    await expect(page.getByText(`${Math.round(row.averageScore)}% avg`).first()).toBeVisible()
    return { finished: row.completedLessons, average: row.averageScore }
  })
  const guardian = await as(browser, GUARDIAN, async (page): Promise<Numbers> => {
    const all = await read<Array<{ wardName: string; lessonsCompleted: number; averageScore: number }>>(
      page,
      '/api/guardian/reports',
    )
    const row = all.find((r) => r.wardName === LEARNER_NAME)!
    await page.goto('/guardian/reports')
    await expect(
      page.getByText(`${row.lessonsCompleted} lessons completed · average ${Math.round(row.averageScore)}%`).first(),
    ).toBeVisible()
    return { finished: row.lessonsCompleted, average: row.averageScore }
  })
  return { learner, teacher, guardian }
}
