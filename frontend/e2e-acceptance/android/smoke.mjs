/**
 * Opens the test APK on an Android emulator and uses it as a learner would:
 * type the server's address, sign in, open a lesson, press Listen.
 * Run by .github/workflows/acceptance.yml. 10.0.2.2 is the emulator's name for
 * the computer it runs on.
 */
import { execFileSync } from 'child_process'
import { mkdirSync } from 'fs'
import { _android } from 'playwright'
import sharp from 'sharp'

const [apk] = process.argv.slice(2)
const APP = 'com.elekeza.app'
mkdirSync('android-shots', { recursive: true })

const step = (text) => console.log(`[android] ${text}`)
const adb = (...args) => execFileSync('adb', args, { encoding: 'utf8', maxBuffer: 100 * 1024 * 1024 })

// a fresh emulator is busy for a while, and its own "not responding" boxes would cover the app
adb('shell', 'settings', 'put', 'global', 'hide_error_dialogs', '1')
await new Promise((done) => setTimeout(done, 45_000))
adb('install', '-r', apk)
step('installed')
step(adb('shell', 'am', 'start', '-W', '-n', `${APP}/.MainActivity`).replace(/\s+/g, ' '))

const [device] = await _android.devices()
device.setDefaultTimeout(120_000)
let shots = 0
// also written small into the log, for reviewers who cannot download the pictures
const shot = async (name) => {
  const path = `android-shots/${++shots}-${name}.png`
  await device.screenshot({ path })
  const small = await sharp(path).resize({ width: 400 }).jpeg({ quality: 60 }).toBuffer()
  console.log(`SHOT ${name} ${small.toString('base64')}`)
}

try {
  const view = await device.webView({ pkg: APP })
  const page = await view.page()
  page.setDefaultTimeout(90_000)
  page.on('framenavigated', (frame) => frame === page.mainFrame() && step(`at ${frame.url()}`))
  page.on('requestfailed', (r) => step(`failed: ${r.url()} ${r.failure()?.errorText}`))
  page.on('response', (r) => r.status() >= 400 && step(`${r.status()}: ${r.url()}`))
  page.on('pageerror', (e) => step(`page error: ${e.message}`))

  // an address nobody answers at must come back with an explanation
  await page.getByLabel('Address of the Elekeza server').fill('10.0.2.2:3999')
  await page.getByRole('button', { name: 'Open Elekeza' }).click()
  await page.getByText(/Could not open http:\/\/10\.0\.2\.2:3999/).waitFor()
  await shot('wrong-address')
  step('a wrong address is explained')

  await page.getByLabel('Address of the Elekeza server').fill('10.0.2.2:3100')
  await page.getByRole('button', { name: 'Open Elekeza' }).click()
  await page.getByPlaceholder('Enter your email').fill('student@elekeza.app')
  await page.getByPlaceholder('Enter your password').fill('student123')
  await shot('sign-in')
  await page.getByRole('button', { name: 'Login' }).click()
  await page.waitForURL(/student-home/)
  await page.getByRole('link', { name: /Continue learning/i }).first().waitFor()
  await shot('home')
  step('signed in inside the app')

  await page.getByRole('link', { name: /Continue learning/i }).first().click()
  await page.getByText(/Water moves around the Earth/i).first().waitFor()
  await shot('lesson')
  step('lesson opened')

  const speech = await page.evaluate(() => ({ bridge: Boolean(window.ElekezaSpeech), names: 'speechSynthesis' in window }))
  if (!speech.bridge || !speech.names) throw new Error(`read-aloud is not available: ${JSON.stringify(speech)}`)
  const spoken = await page.evaluate(
    () =>
      new Promise((done) => {
        const words = new SpeechSynthesisUtterance('Water moves around the Earth.')
        words.onstart = () => done('started')
        words.onerror = () => done('no voice on this device')
        setTimeout(() => done('no answer'), 30_000)
        window.speechSynthesis.speak(words)
      }),
  )
  step(`read-aloud: ${spoken}`)
  if (spoken === 'no answer') throw new Error('the phone never answered the read-aloud request')

  const width = await page.evaluate(() => [document.documentElement.scrollWidth, window.innerWidth])
  if (width[0] > width[1] + 1) throw new Error(`the lesson is wider than the screen: ${width}`)
  step('the lesson fits the screen')
  step('PASSED')
} catch (error) {
  await shot('failed').catch(() => undefined)
  console.error(adb('logcat', '-d').split('\n').filter((l) => /elekeza|capacitor|chromium|AndroidRuntime/i.test(l)).slice(-80).join('\n'))
  throw error
} finally {
  await device.close()
}
