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

const invoked = process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href
if (invoked) {
  const processStarted = performance.now()
  const source = readFileSync(process.argv[2], 'utf8')
  const repeats = Math.max(1, Number(process.argv[3] || 1))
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
