import { execFileSync } from 'node:child_process'
import { resolve } from 'node:path'
import { readFileSync } from 'node:fs'
import { pathToFileURL } from 'node:url'

function publishedSvg(source) {
  return source.replace(/\\"/g, '"')
}

export function measureKondeSource(source) {
  const svg = publishedSvg(source)
  const metric = { coordinates: 0, multipleOf5: 0, multipleOf40: 0, multipleOf400: 0 }
  const add = (value) => {
    metric.coordinates += 1
    if (value % 5 === 0) metric.multipleOf5 += 1
    if (value % 40 === 0) metric.multipleOf40 += 1
    if (value % 400 === 0) metric.multipleOf400 += 1
  }
  for (const match of svg.matchAll(/points="([^"]*)"/g)) {
    for (const number of match[1].matchAll(/\d+/g)) add(Number(number[0]))
  }
  for (const match of svg.matchAll(/\b(?:x1|y1|x2|y2|cx|cy)="(\d+)"/g)) add(Number(match[1]))
  return metric
}

export function kondeMetricReport(metric) {
  return {
    schema_version: '1.0',
    external_id: 'konde:metric-simulation',
    source: 'longoka-games',
    canon_write: false,
    hypothesis_status: 'not-canon',
    coordinates: metric.coordinates,
    multiple_of_5: metric.multipleOf5,
    multiple_of_40: metric.multipleOf40,
    multiple_of_400: metric.multipleOf400,
  }
}

export function measureKondeNative(file, repeats, runtime) {
  if (!Number.isSafeInteger(repeats) || repeats < 1 || repeats > 2147483647) throw new Error('KONDE_INVALID_REPEATS')
  const wsl = process.platform === 'win32' && runtime.startsWith('wsl:')
  const bin = wsl ? runtime.slice(4) : runtime
  if (wsl && !bin.startsWith('/')) throw new Error('KONDE_WSL_ABSOLUTE_PATH_REQUIRED')
  const input = wsl ? execFileSync('wsl.exe', ['-d', 'Ubuntu', '--exec', 'wslpath', '-a', resolve(file)], {encoding:'utf8', timeout:30000}).trim() : resolve(file)
  const raw = execFileSync(wsl ? 'wsl.exe' : bin, wsl ? ['-d','Ubuntu','--exec',bin,input,String(repeats)] : [input,String(repeats)], {encoding:'utf8',timeout:120000})
  const report = JSON.parse(raw)
  if (report.schema_version !== '1.0' || report.external_id !== 'konde:metric-simulation' || report.source !== 'longoka-games' || report.canon_write !== false || report.hypothesis_status !== 'not-canon' || report.repeats !== repeats || !['coordinates','multiple_of_5','multiple_of_40','multiple_of_400','input_bytes','compute_us','process_us'].every(k => Number.isSafeInteger(report[k]) && report[k] >= 0)) throw new Error('KONDE_NATIVE_INVALID_REPORT')
  report.compute_ms = Math.round(report.compute_us / 1000)
  report.process_ms = Math.round(report.process_us / 1000)
  report.elapsed_ms = report.compute_ms
  return report
}

const invoked = process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href
if (invoked) {
  const processStarted = performance.now()
  const source = readFileSync(process.argv[2], 'utf8')
  const repeats = Math.max(1, Number(process.argv[3] || 1))
  const runtime = process.env.KONDE_METRIC_RUNTIME
  if (runtime) {
    const report = measureKondeNative(process.argv[2], repeats, runtime)
    const expected = kondeMetricReport(measureKondeSource(source))
    if (Object.keys(expected).some(k => expected[k] !== report[k]) || report.input_bytes !== Buffer.byteLength(source)) throw new Error('KONDE_NATIVE_PARITY_MISMATCH')
    process.stdout.write(JSON.stringify(report) + '\n')
  } else {
  const computeStarted = performance.now()
  let metric = measureKondeSource(source)
  for (let i = 1; i < repeats; i += 1) metric = measureKondeSource(source)
  const report = kondeMetricReport(metric)
  report.repeats = repeats
  report.input_bytes = Buffer.byteLength(source)
  report.compute_ms = Math.round(performance.now() - computeStarted)
  report.process_ms = Math.round(performance.now() - processStarted)
  report.elapsed_ms = report.compute_ms
  process.stdout.write(JSON.stringify(report) + '\n')
  }
}
