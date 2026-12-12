import { test } from 'node:test'
import assert from 'node:assert/strict'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import { spawnSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'

test('offline launcher cache, invalidation and lock', { skip: process.platform === 'win32' }, () => {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'root-replay-'))
  try {
    fs.copyFileSync(fileURLToPath(new URL('./run-noun-divergence.mjs', import.meta.url)), path.join(root, 'run-noun-divergence.mjs'))
    fs.mkdirSync(path.join(root, 'target'))
    fs.mkdirSync(path.join(root, 'bin'))
    const git = (...args) => {
      const r = spawnSync('git', args, { cwd: root, encoding: 'utf8' })
      assert.equal(r.status, 0, r.stderr)
    }
    git('init'); git('add', 'run-noun-divergence.mjs')
    git('-c', 'user.name=Test', '-c', 'user.email=test@example.invalid', 'commit', '-m', 'fixture')
    const fake = path.join(root, 'bin/mvn')
    fs.writeFileSync(fake, '#!/bin/sh\necho run >> target/calls\ncp target/nzeyitu-input.json target/recorded-root-index.json\n', { mode: 0o755 })
    const input = path.join(root, 'target/nzeyitu-input.json')
    const output = path.join(root, 'target/recorded-root-index.json')
    fs.writeFileSync(input, 'first')
    const run = () => spawnSync(process.execPath, ['run-noun-divergence.mjs', '--root-index-from-export'], {
      cwd: root, encoding: 'utf8', env: { ...process.env, PATH: path.join(root, 'bin') + path.delimiter + process.env.PATH, KIKONGO_BOOK_ENV_FILE: path.join(root, 'missing.env') }
    })
    const ok = () => { const r = run(); assert.equal(r.status, 0, r.stderr); return r }
    const calls = () => fs.readFileSync(path.join(root, 'target/calls'), 'utf8').trim().split('\n').length
    ok(); assert.equal(calls(), 1)
    assert.match(ok().stdout, /UNCHANGED/); assert.equal(calls(), 1)
    fs.writeFileSync(input, 'second'); ok(); assert.equal(calls(), 2)
    fs.writeFileSync(output, 'damaged'); ok(); assert.equal(calls(), 3)
    fs.appendFileSync(path.join(root, 'run-noun-divergence.mjs'), '\n// dirty\n')
    ok(); ok(); assert.equal(calls(), 5)
    fs.mkdirSync(path.join(root, 'target/.noun-divergence.lock'))
    assert.equal(run().status, 2); assert.equal(calls(), 5)
  } finally { fs.rmSync(root, { recursive: true, force: true }) }
})
