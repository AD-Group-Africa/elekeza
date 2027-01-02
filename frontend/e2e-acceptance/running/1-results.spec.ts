import { writeFileSync } from 'fs'
import { expect, test } from '@playwright/test'
import { openSeededQuiz } from '../../e2e/helpers'
import { numbersEverywhere } from '../numbers'

test('a quiz result is stored and every person sees the same numbers', async ({ page, browser }) => {
  await openSeededQuiz(page)
  for (let i = 0; i < 30; i += 1) {
    await page.locator('button:has-text("A.")').first().click()
    const submit = page.getByRole('button', { name: 'Submit' })
    if (await submit.isVisible().catch(() => false)) {
      await submit.click()
      break
    }
    await page.getByRole('button', { name: /^Next$/ }).click()
  }
  await expect(page.getByText('Quiz Complete!')).toBeVisible()
  const shown = Number((await page.locator('text=/^\\d+%$/').first().textContent())!.replace('%', ''))
  // the demo quiz has two questions and "A" is right for one of them
  expect(shown).toBe(50)

  const seen = await numbersEverywhere(browser)
  expect(seen.teacher).toEqual(seen.learner)
  expect(seen.guardian).toEqual(seen.learner)
  writeFileSync('acceptance-numbers.json', JSON.stringify(seen))
})
