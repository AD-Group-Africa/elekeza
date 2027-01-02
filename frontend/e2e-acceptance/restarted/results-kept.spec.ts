import { readFileSync } from 'fs'
import { expect, test } from '@playwright/test'
import { numbersEverywhere } from '../numbers'

test('results are still there after the server restarts', async ({ browser }) => {
  const before = JSON.parse(readFileSync('acceptance-numbers.json', 'utf8'))
  expect(await numbersEverywhere(browser)).toEqual(before)
})
