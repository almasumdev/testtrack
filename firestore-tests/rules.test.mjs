/**
 * The rules allow two things: reading the update policy, and deleting your own old push token.
 * Everything else is refused.
 */
import fs from 'node:fs'
import {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} from '@firebase/rules-unit-testing'
import { collection, doc, getDoc, getDocs, setDoc, deleteDoc } from 'firebase/firestore'

const RULES = fs.readFileSync(
  process.argv[2] ?? new URL('../firestore.rules', import.meta.url), 'utf8')

const env = await initializeTestEnvironment({
  projectId: 'rules-test',
  firestore: { rules: RULES, host: '127.0.0.1', port: 8080 },
})

const ME = 'uid-me'
const OTHER = 'uid-other'
const PHONE = 'install-1'

let pass = 0, fail = 0
async function check(name, fn) {
  try { await fn(); console.log(`  PASS  ${name}`); pass++ }
  catch (e) { console.log(`  FAIL  ${name}\n        ${String(e).split('\n')[0]}`); fail++ }
}

const as = (uid) => env.authenticatedContext(uid).firestore()
const anon = () => env.unauthenticatedContext().firestore()
const token = (db, uid, id = PHONE) => doc(db, 'users', uid, 'tokens', id)

async function seed() {
  await env.clearFirestore()
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore()
    await setDoc(doc(db, 'config', 'app'), { latestBuild: 114 })
    await setDoc(token(db, ME), { token: 'mine' })
    await setDoc(token(db, OTHER), { token: 'theirs' })
    await setDoc(doc(db, 'users', ME), { name: 'Me' })
    await setDoc(doc(db, 'apps', 'com.me.app'), { ownerUid: ME })
    await setDoc(doc(db, 'groups', 'g1'), { memberUids: [ME] })
  })
}

console.log('\nwhat the rules allow\n')
await seed()

await check('the update policy can be read signed out', () =>
  assertSucceeds(getDoc(doc(anon(), 'config', 'app'))))

await check('config cannot be listed', () =>
  assertFails(getDocs(collection(as(ME), 'config'))))

await check('config cannot be written', () =>
  assertFails(setDoc(doc(as(ME), 'config', 'app'), { latestBuild: 999 })))

await check('somebody else cannot delete my token', () =>
  assertFails(deleteDoc(token(as(OTHER), ME))))

await check('a signed-out app cannot delete a token', () =>
  assertFails(deleteDoc(token(anon(), ME))))

await check('I cannot read my own token', () =>
  assertFails(getDoc(token(as(ME), ME))))

await check('I cannot list my tokens', () =>
  assertFails(getDocs(collection(as(ME), 'users', ME, 'tokens'))))

await check('I cannot write a token', () =>
  assertFails(setDoc(token(as(ME), ME), { token: 'new' })))

await check('I can delete my own token', () =>
  assertSucceeds(deleteDoc(token(as(ME), ME))))

// A phone that never wrote one still runs the delete once, and must not be refused for it.
await check('deleting a token that is not there is fine', () =>
  assertSucceeds(deleteDoc(token(as(ME), ME, 'install-never'))))

for (const [name, path] of [['users', ['users', ME]], ['apps', ['apps', 'com.me.app']], ['groups', ['groups', 'g1']]]) {
  await check(`${name} cannot be read`, () => assertFails(getDoc(doc(as(ME), ...path))))
  await check(`${name} cannot be listed`, () => assertFails(getDocs(collection(as(ME), name))))
  await check(`${name} cannot be written`, () => assertFails(setDoc(doc(as(ME), ...path), {})))
  await check(`${name} cannot be deleted`, () => assertFails(deleteDoc(doc(as(ME), ...path))))
}

console.log(`\n${pass} passed, ${fail} failed\n`)
await env.cleanup()
process.exit(fail === 0 ? 0 : 1)
