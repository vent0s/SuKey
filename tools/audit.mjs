// SPDX-License-Identifier: GPL-3.0-only
// Run from the repository root. Never echo content, Git errors, or unsafe paths.
import { execFileSync } from 'node:child_process'
import { lstatSync, readFileSync } from 'node:fs'

const rules = [
  ['email', /[\w.+%-]+@(?!users\.noreply\.github\.com(?![\w.-]))[\w.-]+\.[a-z]{2,}/i],
  ['local path', /(?:\b[a-z]:[\\/]|\/(?:home|Users|storage\/emulated|data\/user)\/|\\\\[\w.-]+\\)/i],
  ['internal endpoint', /(?:\b(?:10|127)\.\d+|192\.168|172\.(?:1[6-9]|2\d|3[01]))\.\d+\.\d+\b|[\w.-]+\.(?:local|internal|lan)\b/i],
  ['private key', /-----BEGIN (?:[A-Z\d]+ )*PRIVATE KEY(?: BLOCK)?-----/],
  ['credential', /\b(?:gh[pousr]_[\w]{20,}|github_pat_[\w]{20,}|(?:AKIA|ASIA)[A-Z\d]{16}|AIza[\w-]{35}|sk-[\w-]{20,}|xox[baprs]-[\w-]{10,})/],
  ['authorization', /\bbearer\s+[\w.+/=-]{10,}|\bbasic\s+[a-z\d+/]{12,}={0,2}|\beyJ[\w-]{8,}\.[\w-]{8,}\.[\w-]+/i],
  ['embedded login', /\b[a-z][\w+.-]*:\/\/[^/\s]+@/i],
  ['secret value', /(?:passw(?:or)?d|secret|api[_-]?key|access[_-]?key|token|client[_-]?secret|authorization|signing[_-]?key|密码|密钥|令牌)["']?\s*[:=：]\s*["']?[^\s"'<>$}{,;]{3,}/i],
  ['phone or identity number', /(?<![\da-z])(?:1[3-9]\d[ -]?\d{4}[ -]?\d{4}|\d{17}[\dx])(?![\da-z])/i],
  ['hidden control', /[\u200b\u202a-\u202e\u2066-\u2069]/u],
]
const privatePath = /(?:^|\/)(?:\.(?:agents|codex|claude|ssh|aws|review|idea|vscode)|\.env(?!\.example$)(?:\..*)?|(?:local|signing|keystore|secrets)\.properties|id_(?:rsa|ed25519|ecdsa)|(?:credentials|google-services|service-account.*)\.json|.*\.(?:pem|key|jks|pfx|p12|keystore|db|sqlite\d*|log|logcat|hprof|userdb(?:\.txt)?))(?=\/|$)/i
const objectId = /^(?:[a-f0-9]{40}|[a-f0-9]{64})$/
const decoder = new TextDecoder('utf-8', { fatal: true })
let issues = 0
let checked = 0

function git(args, input) {
  return execFileSync('git', ['--no-replace-objects', ...args], {
    input, maxBuffer: 128 * 1024 * 1024, stdio: ['pipe', 'pipe', 'pipe'],
  })
}

function report(label, category) {
  if (++issues <= 20) console.error('%s — %s', label, category)
}

function scan(buffer, label) {
  checked++
  if (buffer.includes(0)) return report(label, 'binary needs manual review')
  let text
  try {
    text = decoder.decode(buffer)
  } catch {
    return report(label, 'invalid UTF-8')
  }
  for (const [i, line] of text.split(/\r\n?|\n/).entries()) {
    for (const [category, pattern] of rules) {
      const subject = category === 'email' ? line.replace(/(?<![\w.+%-])noreply@github\.com(?![\w.-])/gi, '') : line
      if (pattern.test(subject)) report(label + ':' + (i + 1), category)
    }
  }
}

function checkPath(path, fallback) {
  if (privatePath.test(path) || /[\x00-\x1f]/.test(path) || rules.some(([, re]) => re.test(path))) {
    report(fallback, 'restricted name')
    return fallback
  }
  return path
}

// Read immutable objects directly, so an unstaged edit cannot mask staged data.
function objects(entries) {
  if (!entries.size) return
  const ids = [...entries.keys()]
  if (!ids.every(id => objectId.test(id))) throw Error()
  const data = git(['cat-file', '--batch'], ids.join('\n') + '\n')
  let start = 0
  for (const [id, label] of entries) {
    const end = data.indexOf(10, start)
    const [oid, type, size] = data.toString('ascii', start, end).split(' ')
    start = end + 1
    const stop = start + Number(size)
    if (end < 0 || oid !== id || data[stop] !== 10) throw Error()
    const value = data.subarray(start, stop)
    if (type === 'tree') {
      // Each Git tree entry is "<mode> <name>" + NUL + the raw object ID.
      let pos = 0
      while (pos < value.length) {
        const nul = value.indexOf(0, pos)
        if (nul < 0) throw Error()
        const entry = decoder.decode(value.subarray(pos, nul))
        if (!/^(?:100644|100755|40000) /.test(entry)) report(label, 'non-regular entry')
        checkPath(entry.slice(entry.indexOf(' ') + 1), label)
        pos = nul + 1 + id.length / 2
      }
    } else if (['blob', 'commit', 'tag'].includes(type)) {
      scan(value, type + ' ' + label)
    } else throw Error()
    start = stop + 1
  }
}

function workspace() {
  const paths = decoder.decode(git(['ls-files', '-z', '--cached', '--others', '--exclude-standard']))
  for (const path of new Set(paths.split('\0').filter(Boolean))) {
    const label = checkPath(path, 'worktree')
    if (!lstatSync(path).isFile()) report(label, 'non-regular entry')
    else scan(readFileSync(path), label)
  }
}

function staged() {
  const entries = new Map()
  const index = decoder.decode(git(['ls-files', '--stage', '-z']))
  for (const record of index.split('\0').filter(Boolean)) {
    const tab = record.indexOf('\t')
    const [mode, id, stage] = record.slice(0, tab).split(' ')
    if (stage !== '0' || !/^100(?:644|755)$/.test(mode)) report('index', 'unmerged or non-regular entry')
    entries.set(id, checkPath(record.slice(tab + 1), 'index'))
  }
  objects(entries)
  for (const role of ['GIT_AUTHOR_IDENT', 'GIT_COMMITTER_IDENT']) scan(git(['var', role]), role)
}

function history(tips) {
  if (!tips.length) return
  if (!tips.every(id => objectId.test(id))) throw Error()
  if (git(['rev-parse', '--is-shallow-repository']).toString().trim() !== 'false') throw Error()
  const ids = git(['rev-list', '--objects', '--no-object-names', '--stdin'], tips.join('\n') + '\n')
  objects(new Map(ids.toString().trim().split('\n').map(id => [id, id.slice(0, 12)])))
}

function outgoing() {
  const tips = []
  for (const row of decoder.decode(readFileSync(0)).split('\n').filter(Boolean)) {
    const [local, id, remote, old] = row.split(' ')
    if (!objectId.test(id) || !objectId.test(old)) throw Error()
    checkPath(local, 'local ref')
    checkPath(remote, 'remote ref')
    if (!/^0+$/.test(id)) tips.push(id)
  }
  history(tips)
}

try {
  switch (process.argv[2]) {
    case 'worktree': workspace(); break
    case 'staged': staged(); break
    case 'message': scan(readFileSync(process.argv[3]), 'message'); break
    case 'history': history([git(['rev-parse', '--verify', 'HEAD']).toString().trim()]); break
    case 'push': outgoing(); break
    default: throw Error()
  }
  console.log('Privacy audit: %d items checked, %d findings.', checked, issues)
  if (issues) process.exitCode = 1
} catch {
  console.error('Privacy audit incomplete. Check Git history, file formats, size limits and invocation.')
  process.exitCode = 2
}
