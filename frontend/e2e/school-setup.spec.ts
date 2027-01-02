import { test, expect, type Page } from '@playwright/test'
import { LEARNER, SCHOOL_ADMIN, TEACHER, login } from './helpers'

/** What a school does in its first week: staff, learners, consent, lessons. */

const run = Date.now()

/** A fresh browser session for someone other than the page's current user. */
async function switchUser(page: Page) {
  // Let the app finish any page change of its own first, or it cuts this one off.
  await page.waitForLoadState('networkidle').catch(() => {})
  await page.context().clearCookies()
  await page.goto('/login')
  await page.evaluate(() => {
    localStorage.clear()
    sessionStorage.clear()
  })
}

/** Creates a lesson from pasted text and returns its title. */
async function createLesson(page: Page, title: string) {
  const status = await page.evaluate(async (lessonTitle) => {
    const { token } = await (await fetch('/api/auth/csrf')).json()
    const res = await fetch('/api/content/upload/text', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': token },
      body: JSON.stringify({ title: lessonTitle, text: 'The sun heats water. The water turns into vapour.' }),
    })
    return res.status
  }, title)
  expect(status).toBe(200)
}

test('a school admin adds a teacher, who must choose a new password', async ({ page }) => {
  const email = `new-teacher-${run}@school.test`
  await login(page, SCHOOL_ADMIN.email, SCHOOL_ADMIN.password)
  await page.goto('/admin/staff')
  await page.locator('#staff-name').fill('New Teacher')
  await page.locator('#staff-email').fill(email)
  await page.getByTestId('create-staff-submit').click()

  const notice = await page.getByText('One-time password:').innerText()
  const temporary = /One-time password: (\S+)/.exec(notice)![1]
  await expect(page.getByTestId(`staff-row-${email}`)).toBeVisible()

  await switchUser(page)
  await page.getByPlaceholder('Enter your email').fill(email)
  await page.getByPlaceholder('Enter your password').fill(temporary)
  await page.getByRole('button', { name: 'Login' }).click()

  await expect(page.getByTestId('change-password-form')).toBeVisible()
  await page.locator('#current-password').fill(temporary)
  await page.locator('#new-password').fill('MyOwnPass2027')
  await page.locator('#confirm-password').fill('MyOwnPass2027')
  await page.getByTestId('change-password-submit').click()
  await expect(page.getByTestId('change-password-form')).toBeHidden()

  await switchUser(page)
  await login(page, email, 'MyOwnPass2027')
  await expect(page).toHaveURL(/\/teacher/)
})

test('a school admin imports learners from a CSV file', async ({ page }) => {
  await login(page, SCHOOL_ADMIN.email, SCHOOL_ADMIN.password)
  await page.goto('/school/import')
  await page.locator('#csv-file').setInputFiles({
    name: 'learners.csv',
    mimeType: 'text/csv',
    buffer: Buffer.from(
      'firstName,lastName,grade,sneType,guardianEmail,guardianPhone,guardianName,guardianRelationship\n' +
        `Zuri,Import${run},Grade 4,NONE,zuri-parent-${run}@example.com,+254700000099,Parent Demo,Mother\n` +
        `Zawadi,Import${run},Grade 5,NONE,,,,\n`,
    ),
  })
  await page.getByRole('button', { name: 'Import learners.csv' }).click()

  await expect(page.getByText('2 students added · 0 failed')).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Learner logins created' })).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Guardian logins created' })).toBeVisible()

  await page.goto('/admin/learners')
  await page.getByLabel('Search learners').fill(`Import${run}`)
  await expect(page.getByRole('button', { name: /Zuri/ })).toBeVisible()
  await expect(page.getByRole('button', { name: /Zawadi/ })).toBeVisible()
})

test('a school admin records a signed consent form', async ({ page }) => {
  await login(page, SCHOOL_ADMIN.email, SCHOOL_ADMIN.password)
  await page.goto('/admin/learners')
  await page.getByLabel('Search learners').fill(LEARNER.email)
  await page.getByRole('button', { name: new RegExp(LEARNER.email) }).click()

  await page.getByLabel('Where the form is kept').fill(`File A, form ${run}`)
  await page.getByTestId('record-consent').click()
  await expect(page.getByText('Saved. The status above is up to date.')).toBeVisible()
  await expect(page.getByText('Status: Given')).toBeVisible()
})

// The dev backend does not enforce consent, so the server's answer is imitated
// here. LearnerConsentEnforcementTest covers the real rule.
test('a learner without consent sees the waiting page', async ({ page }) => {
  await login(page, LEARNER.email, LEARNER.password)
  await page.route('**/api/auth/me', async (route) => {
    const response = await route.fetch()
    await route.fulfill({ response, json: { ...(await response.json()), guardianConsentRequired: true } })
  })
  await page.goto('/student-home')
  await expect(page.getByTestId('consent-waiting')).toBeVisible()
})

test('a teacher corrects a lesson and assigns it to a learner', async ({ page }) => {
  const title = `Water lesson ${run}`
  await login(page, TEACHER.email, TEACHER.password)
  await createLesson(page, title)

  await page.goto('/teacher/lessons')
  await page.getByRole('link', { name: `Edit ${title}` }).click()
  await page.locator('#section-body-0').fill('Corrected by the teacher.')
  await page.getByRole('button', { name: 'Add a question' }).click()
  await page.locator('#question-0').fill('What does water turn into?')
  for (const [i, answer] of ['Vapour', 'Sand', 'Stone', 'Salt'].entries()) {
    await page.getByLabel(`Question 1, answer ${i + 1}`).fill(answer)
  }
  await expect(page.getByTestId('lesson-review')).toBeDisabled()
  await page.getByTestId('lesson-edit-save').click()
  await expect(page.getByText('Saved. Learners who have this lesson now see the corrected version.')).toBeVisible()
  await page.getByTestId('lesson-review').click()
  await expect(page.getByText('You have checked this lesson. It is ready to assign.')).toBeVisible()
  await page.getByRole('link', { name: 'View lesson' }).click()
  await expect(page.getByText('Corrected by the teacher.')).toBeVisible()

  await page.goto('/teacher/lessons')
  await page.getByLabel('Search inside lessons', { exact: true }).fill('vapour')
  await page.getByRole('button', { name: /Search inside lessons for/ }).click()
  await expect(page.getByRole('link', { name: title, exact: true })).toBeVisible()

  await page.goto('/teacher/assignments')
  await page.getByRole('button', { name: 'New Assignment' }).click()
  await page.locator('#assign-lesson').selectOption({ label: title })
  await page.locator('#assign-student').selectOption({ label: 'Juma Ali' })
  await page.getByRole('button', { name: 'Assign', exact: true }).click()
  await expect(page.getByText('Assignment created!')).toBeVisible()
  await expect(page.getByRole('heading', { name: title })).toBeVisible()
})

test('the support need a teacher picks sets up the learner\'s screen, and the learner can change it', async ({ page }) => {
  const email = `need-${run}@school.test`
  await login(page, TEACHER.email, TEACHER.password)
  await page.goto('/teacher/students')
  await page.getByRole('button', { name: 'Add Student' }).click()
  await page.locator('#new-student-name').fill(`Need ${run}`)
  await page.locator('#new-student-email').fill(email)
  await page.locator('#new-student-password').fill('FirstPass2027')
  await page.locator('#new-student-sne').selectOption('INTELLECTUAL_DISABILITY')
  await page.getByRole('button', { name: 'Add', exact: true }).click()
  await expect(page.getByText('Student added successfully!')).toBeVisible()

  await switchUser(page)
  await page.getByPlaceholder('Enter your email').fill(email)
  await page.getByPlaceholder('Enter your password').fill('FirstPass2027')
  await page.getByRole('button', { name: 'Login' }).click()
  await page.locator('#current-password').fill('FirstPass2027')
  await page.locator('#new-password').fill('MyOwnPass2027')
  await page.locator('#confirm-password').fill('MyOwnPass2027')
  await page.getByTestId('change-password-submit').click()
  await expect(page.getByTestId('change-password-form')).toBeHidden()

  await page.goto('/student-home')
  await expect(page.locator('html')).toHaveAttribute('data-text-size', 'large')
  const menu = page.getByRole('navigation', { name: 'Main' })
  await expect(menu.getByRole('link', { name: 'My Lessons' })).toBeVisible()
  await expect(menu.getByRole('link', { name: 'Progress' })).toHaveCount(0)

  await page.goto('/dashboard/settings')
  await page.getByRole('button', { name: /Focus/ }).click()
  await page.getByRole('switch', { name: 'Fewer Choices' }).click()
  await expect(menu.getByRole('link', { name: 'Progress' })).toBeVisible()
  await page.reload()
  await expect(menu.getByRole('link', { name: 'Progress' })).toBeVisible()
})

test('a learner can turn rewards off and on again', async ({ page }) => {
  await login(page, LEARNER.email, LEARNER.password)
  const rewards = page.getByRole('region', { name: 'Your rewards' })
  await expect(rewards).toBeVisible()
  const toggle = async () => {
    await page.goto('/dashboard/settings')
    await page.getByRole('button', { name: /Lessons and quizzes/ }).click()
    await page.getByRole('switch', { name: 'Rewards' }).click()
    await page.goto('/student-home')
  }

  await toggle()
  await expect(page.getByRole('heading', { name: /Good/ })).toBeVisible()
  await expect(rewards).toHaveCount(0)
  await page.goto('/progress')
  await expect(page.getByText('Lessons completed')).toBeVisible()
  await expect(page.getByText('Learning streak')).toHaveCount(0)

  await toggle()
  await expect(rewards).toBeVisible()
})
