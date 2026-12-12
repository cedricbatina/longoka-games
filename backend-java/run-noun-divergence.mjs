import fs from 'node:fs'
import { createHash } from 'node:crypto'
import { fileURLToPath } from 'node:url'
import path from 'node:path'
import { spawnSync } from 'node:child_process'
import { spawn } from 'node:child_process'

const args = process.argv.slice(2)
if (args.length && (args.length !== 1 || !['--nzeyitu-export', '--root-index', '--root-index-from-export'].includes(args[0]))) throw new Error('Usage: node run-noun-divergence.mjs [--nzeyitu-export|--root-index|--root-index-from-export]')
const offline = args[0] === '--root-index-from-export'
const env = { ...process.env }
if (!offline) {
const envPath = process.env.KIKONGO_BOOK_ENV_FILE || 'D:/works/lectures/longoka/.env'
for (const line of fs.readFileSync(envPath, 'utf8').split(/\r?\n/)) {
  const trimmed = line.trim()
  if (!trimmed || trimmed.startsWith('#')) continue
  const eq = trimmed.indexOf('=')
  if (eq < 1) continue
  const key = trimmed.slice(0, eq).trim()
  let value = trimmed.slice(eq + 1).trim()
  if ((value.startsWith('"') && value.endsWith('"')) || (value.startsWith("'") && value.endsWith("'"))) {
    value = value.slice(1, -1)
  }
  if (env[key] == null) env[key] = value
}
env.LEX_DB_HOST = env.NUXT_MYSQL_HOST || env.DB_HOST || env.LEX_DB_HOST
env.LEX_DB_PORT = env.NUXT_MYSQL_PORT || env.DB_PORT || env.LEX_DB_PORT || '3306'
env.LEX_DB_NAME = env.NUXT_MYSQL_DATABASE || env.DB_NAME || env.LEX_DB_NAME
env.LEX_DB_USER = env.NUXT_MYSQL_USER || env.DB_USER || env.LEX_DB_USER
env.LEX_DB_PASS = env.NUXT_MYSQL_PASSWORD ?? env.DB_PASSWORD ?? env.LEX_DB_PASS ?? ''

}
const mavenArgs = ['-o', '-q', 'compile', 'exec:java', '-Dexec.mainClass=com.longoka.games.lexikongo.NounClassDivergenceScan']
if (args[0] === '--nzeyitu-export') mavenArgs.push('-Dexec.args="--nzeyitu-export target/nzeyitu-input.json"')
if (args[0] === '--root-index') mavenArgs.push('-Dexec.args="--root-index target/recorded-root-index.json"')
if (offline) mavenArgs.push('-Dexec.args="--root-index-from-export target/nzeyitu-input.json target/recorded-root-index.json"')
// Cache only explicit offline snapshots; never claim remote DB freshness.
const root = path.dirname(fileURLToPath(import.meta.url))
const input = path.join(root, 'target/nzeyitu-input.json')
const output = path.join(root, 'target/recorded-root-index.json')
const receipt = output + '.cache.json'
const hash = file => {
  const digest = createHash('sha256')
  const fd = fs.openSync(file, 'r')
  try {
    const buffer = Buffer.allocUnsafe(65536)
    let count
    while ((count = fs.readSync(fd, buffer, 0, buffer.length, null)) > 0)
      digest.update(buffer.subarray(0, count))
    return digest.digest('hex')
  } finally { fs.closeSync(fd) }
}
function fingerprint() {
  const git = args => spawnSync('git', args, { cwd: root, encoding: 'utf8' })
  const head = git(['rev-parse', 'HEAD'])
  const status = git(['status', '--porcelain', '--untracked-files=all', '--', 'src', 'pom.xml', 'run-noun-divergence.mjs'])
  if (head.status !== 0 || status.status !== 0 || status.stdout.trim()) return null
  return { source: hash(input), engine: head.stdout.trim() }
}
// All launcher modes share the same target directory and Maven build.
fs.mkdirSync(path.join(root, 'target'), { recursive: true })
const lock = path.join(root, 'target/.noun-divergence.lock')
try {
  fs.mkdirSync(lock)
} catch (error) {
  if (error.code === 'EEXIST') {
    console.error('BUSY: launcher lock exists; verify no active process before manual removal')
    process.exit(2)
  }
  throw error
}
process.on('exit', () => {
  try { fs.rmdirSync(lock) } catch (error) { console.warn('Lock cleanup:', error.message) }
})
// A direct DB index rebuild must invalidate the offline receipt too.
if (args[0] === '--root-index') fs.rmSync(receipt, { force: true })
let before = null
if (offline) {
  before = fingerprint()
  if (before) {
    try {
      const previous = JSON.parse(fs.readFileSync(receipt, 'utf8'))
      if (previous.source === before.source && previous.engine === before.engine &&
          previous.output === hash(output)) {
        console.log('UNCHANGED: local snapshot and verified output; remote freshness not checked')
        process.exit(0)
      }
    } catch { /* Missing or damaged cache: rebuild. */ }
  }
  fs.rmSync(receipt, { force: true })
}
const child = spawn(
  'mvn',
  mavenArgs,
  { cwd: root, env, stdio: 'inherit', shell: true },
)
child.on('error', error => { console.error(error.message); process.exitCode = 1 })
child.on('exit', (code) => {
  if (code === 0 && offline && before) {
    try {
      const after = fingerprint()
      if (after && after.source === before.source && after.engine === before.engine) {
        const tmp = receipt + '.' + process.pid + '.tmp'
        fs.writeFileSync(tmp, JSON.stringify({ ...after, output: hash(output) }))
        fs.renameSync(tmp, receipt)
      }
    } catch (error) { console.warn('Cache not recorded:', error.message) }
  }
  process.exit(code ?? 1)
})
