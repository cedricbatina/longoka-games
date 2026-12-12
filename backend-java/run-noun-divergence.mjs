import fs from 'node:fs'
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
const child = spawn(
  'mvn',
  mavenArgs,
  { env, stdio: 'inherit', shell: true },
)
child.on('error', error => { console.error(error.message); process.exitCode = 1 })
child.on('exit', (code) => process.exit(code ?? 1))
