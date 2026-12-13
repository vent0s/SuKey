// SPDX-License-Identifier: GPL-3.0-only
import { execFileSync } from 'node:child_process'
import { readFileSync } from 'node:fs'
import { posix } from 'node:path'
import { Script } from 'node:vm'
import { createHash } from 'node:crypto'
import assert from 'node:assert/strict'

const files = new Set(execFileSync('git', ['ls-files', '-z', '--cached', '--others', '--exclude-standard'],
  { encoding: 'utf8' }).split('\0').filter(Boolean))
const license = createHash('sha256').update(readFileSync('LICENSE')).digest('hex')
assert.ok(license === '3972dc9744f6499f0f9b2dbf76696f2ae7ad8af9b23dde66d6af86c9dfb36986', 'Unexpected GPLv3 text')

let count = 0
for (const file of files) {
  const md = file.endsWith('.md')
  if (!md && !file.match(/^docs\/visual\/.*\.(html|css)$/)) continue
  const text = readFileSync(file, 'utf8')
  const links = md ? /\[[^\]]*\]\(([^)\s]+)\)/g : /(?:href|src)\s*=\s*["']([^"']+)["']/gi
  for (const [, link] of text.matchAll(links)) {
    if (md && link.startsWith('https://')) continue
    const [name, fragment] = link.split('#')
    const dest = name ? posix.join(posix.dirname(file), decodeURIComponent(name)) : file
    assert.ok(files.has(dest), 'Missing or external link in ' + file)
    if (fragment && dest.endsWith('.html')) {
      assert.ok(readFileSync(dest, 'utf8').includes('id="' + decodeURIComponent(fragment) + '"'), 'Missing target in ' + file)
    }
    count++
  }
  if (md) continue
  assert.ok(!/@import|url\(\s*['"]?(?:https?:|\/\/)/i.test(text), 'External resource in ' + file)
  for (const [, code] of text.matchAll(/<script>([\s\S]*?)<\/script>/gi)) {
    new Script(code, { filename: file })
    for (const [, id] of code.matchAll(/getElementById\(['"]([^'"]+)['"]\)/g)) {
      assert.ok(text.includes('id="' + id + '"'), 'Missing DOM target in ' + file)
    }
  }
}
console.log('Checked GPLv3, handbook scripts and %d local links.', count)
