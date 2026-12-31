import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { measureKondeSource, kondeMetricReport } from './konde-metric.mjs'

const source = `
  <polyline points="2000,2200 1600,2200 1600,2600" />
  <circle cx="1600" cy="3000" r="80" />
  <line x1="680" y1="2600" x2="1480" y2="2600" />
`

test('the published step is not the unvalidated five-to-one hypothesis', () => {
  const metric = measureKondeSource(source)
  assert.equal(metric.coordinates, 12)
  assert.equal(metric.multipleOf5, metric.coordinates)
  assert.ok(metric.multipleOf400 < metric.coordinates)
  const report = kondeMetricReport(metric)
  assert.equal(report.canon_write, false)
  assert.equal(report.hypothesis_status, 'not-canon')
  assert.equal(report.external_id, 'konde:metric-simulation')
  const published = readFileSync(new URL('../../../longoka/server/data/kondeCoverGlyphBundle.js', import.meta.url), 'utf8')
  const publishedMetric = measureKondeSource(published)
  assert.ok(publishedMetric.coordinates > 0)
  assert.equal(publishedMetric.multipleOf5, publishedMetric.coordinates)
  assert.ok(publishedMetric.multipleOf400 < publishedMetric.coordinates)
})

test('the existing native consumer contract stays explicit', () => {
  const fixture = readFileSync(new URL('./konde-parity-fixture.svg', import.meta.url), 'utf8')
  const report = kondeMetricReport(measureKondeSource(fixture))
  assert.equal(report.source, 'longoka-games')
  assert.equal(report.canon_write, false)
  assert.equal(report.hypothesis_status, 'not-canon')
})
