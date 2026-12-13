// SPDX-License-Identifier: GPL-3.0-only
// Synthetic fixtures only. Never write test objects into the developer's repository.
import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { copyFileSync, mkdirSync, mkdtempSync, realpathSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { basename, dirname, join, resolve } from 'node:path'

const parent = realpathSync(tmpdir())
const cwd = mkdtempSync(join(parent, 'sukey-audit-'))
const env = { ...process.env }
for (const name of Object.keys(env)) if (name.startsWith('GIT_')) delete env[name]
env.GIT_CONFIG_NOSYSTEM = '1'
env.GIT_CONFIG_GLOBAL = join(cwd, 'no-global-config')
const script = resolve('tools/audit.mjs')
const fakeMail = ['sample', 'example.invalid'].join('@')
const syntheticValue = 'ghp' + '_' + 'z'.repeat(36)

function run(file, args, status = 0, input) {
  const r = spawnSync(file, args, { cwd, env, input, encoding: 'utf8' })
  assert.equal(r.status, status, 'Unexpected status for ' + basename(file) + ' ' + basename(args[0]))
  const output = r.stdout + r.stderr
  assert.ok(!output.includes(syntheticValue) && !output.includes(fakeMail), 'Finding leaked into output')
  return output.trim()
}
const git = (...args) => run('git', args)
const audit = (mode, status = 0, input) => run(process.execPath, [script, mode], status, input)
const write = (path, content) => writeFileSync(join(cwd, path), content)

try {
  git('init', '-q', '-b', 'main')
  git('config', 'user.name', 'Example')
  git('config', 'user.email', 'example@users.noreply.github.com')
  git('config', 'core.autocrlf', 'false')
  write('README.md', 'Basic Permissions.\n你好\n')
  git('add', 'README.md')
  audit('staged')
  git('commit', '-q', '-m', 'clean')
  audit('history')
  const clean = git('rev-parse', 'HEAD')

  const fixtures = [
    fakeMail, syntheticValue, ['api_key', 'sample-value'].join('='),
    ['-----BEGIN', 'PRIVATE KEY-----'].join(' '), ['C:', 'Users', 'example'].join('/'),
    ['192', '168', '1', '1'].join('.'), '13' + '2'.repeat(9),
    'https:' + '//name:pass' + '@example.invalid', Buffer.from([0, 1]), Buffer.from([255]),
  ]
  write('message', fixtures.slice(0, 8).join('\n'))
  const findings = run(process.execPath, [script, 'message', 'message'], 1)
  for (let i = 1; i <= 8; i++) assert.ok(findings.includes('message:' + i + ' '))
  for (const fixture of fixtures.slice(8)) {
    write('message', fixture)
    audit('worktree', 1)
  }
  write('message', 'clean')
  write('README.md', syntheticValue)
  git('add', 'README.md')
  write('README.md', 'clean')
  audit('worktree')
  audit('staged', 1)
  git('commit', '-q', '-m', 'synthetic fixture')
  git('add', 'README.md')
  git('commit', '-q', '-m', 'clean again')
  audit('staged')
  audit('history', 1)
  const ref = 'refs/heads/main'
  const update = id => [ref, id, ref, '0'.repeat(40)].join(' ') + '\n'
  audit('push', 0, update(clean))
  audit('push', 1, update(git('rev-parse', 'HEAD')))
  audit('push', 2, 'malformed\n')
  git('config', 'user.email', fakeMail)
  audit('staged', 1)
  git('config', 'user.email', 'example@users.noreply.github.com')
  write('.env', 'fixture')
  git('add', '-f', '.env')
  audit('staged', 1)

  // Run the real hooks. The bare remote is another temporary directory on disk.
  mkdirSync(join(cwd, 'tools'))
  copyFileSync(script, join(cwd, 'tools', 'audit.mjs'))
  git('config', 'core.hooksPath', resolve('.githooks').replaceAll('\\', '/'))
  assert.ok(run('git', ['commit', '-q', '-m', 'reject restricted path'], 1).includes('restricted name'))
  git('restore', '--staged', '.env')
  write('README.md', 'next revision')
  git('add', 'README.md')
  assert.ok(run('git', ['commit', '-q', '-m', fakeMail], 1).includes('email'))
  git('commit', '-q', '-m', 'public message')
  git('init', '--bare', '-q', 'destination.git')
  const blocked = run('git', ['push', './destination.git', 'HEAD:refs/heads/main'], 1)
  assert.ok(blocked.includes('credential'))
  assert.equal(git('ls-remote', './destination.git'), '')
  console.log('Audit tests passed: redaction, index, history, outgoing refs, identity and restricted files.')
} finally {
  const target = realpathSync(cwd)
  if (dirname(target) === parent && basename(target).startsWith('sukey-audit-')) {
    rmSync(target, { recursive: true, force: true })
  }
}
