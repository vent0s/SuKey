// SPDX-License-Identifier: GPL-3.0-only
// Ensures locked, cryptographically verified native C++ source dependencies are extracted in build/native-src/.
import { createHash } from 'node:crypto'
import { spawnSync } from 'node:child_process'
import { existsSync, mkdirSync, readFileSync, renameSync, rmSync, writeFileSync } from 'node:fs'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const repoRoot = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const baseDir = join(repoRoot, 'android', 'app', 'build', 'native-src')
const dlDir = join(baseDir, 'downloads')
const extDir = join(baseDir, 'extracted')

const GIT_DEPS = [
  {
    name: 'librime',
    url: 'https://github.com/rime/librime.git',
    commit: '940d92c2ae9311928c9fcce9ea0e110f00ba2557',
  },
  {
    name: 'yaml-cpp',
    url: 'https://github.com/jbeder/yaml-cpp.git',
    commit: '56e3bb550c91fd7005566f19c079cb7a503223cf',
  },
  {
    name: 'leveldb',
    url: 'https://github.com/google/leveldb.git',
    commit: 'bb74ef739973a70ca9f0d90788a1da89b788c0ad',
  },
]

const ARCHIVE_DEPS = [
  {
    name: 'marisa-trie',
    file: 'marisa-trie-3e87d53b.tar.gz',
    url: 'https://github.com/s-yata/marisa-trie/archive/3e87d53b78e15f2f43783d5e376561a8c9722051.tar.gz',
    gitFallbackUrl: 'https://github.com/s-yata/marisa-trie.git',
    gitCommit: '3e87d53b78e15f2f43783d5e376561a8c9722051',
    sha256: 'c24516edc43be8049ef4e23e50a574d4670036fe3595c49c0f01d4d87ce58f57',
    unpackedName: 'marisa-trie-3e87d53b78e15f2f43783d5e376561a8c9722051',
  },
  {
    name: 'opencc',
    file: 'opencc-025f371d.tar.gz',
    url: 'https://github.com/BYVoid/OpenCC/archive/025f371dc76b598d77384fbdab90c937471844d8.tar.gz',
    gitFallbackUrl: 'https://github.com/BYVoid/OpenCC.git',
    gitCommit: '025f371dc76b598d77384fbdab90c937471844d8',
    sha256: '8b27931630abab1136b7c3ee920e4a95e78cb84a3cab4670198172bc82104844',
    unpackedName: 'OpenCC-025f371dc76b598d77384fbdab90c937471844d8',
  },
  {
    name: 'boost',
    file: 'boost-1.92.0-cmake.tar.xz',
    url: 'https://github.com/boostorg/boost/releases/download/boost-1.92.0/boost-1.92.0-cmake.tar.xz',
    sha256: '9bed76128d4e46755dbe818487788c6fceb6f72b378f4daa49b7e1e600d9088d',
    unpackedName: 'boost-1.92.0',
  },
]

function runGitCheckout(dir, url, commit) {
  rmSync(dir, { recursive: true, force: true })
  mkdirSync(dir, { recursive: true })
  const run = args => {
    const r = spawnSync('git', ['-C', dir, ...args], { encoding: 'utf8', stdio: 'inherit' })
    if (r.status !== 0) throw new Error(`git ${args.join(' ')} failed`)
  }
  run(['init', '-q'])
  run(['remote', 'add', 'origin', url])
  run(['fetch', '-q', '--depth', '1', 'origin', commit])
  run(['checkout', '-q', 'FETCH_HEAD'])
  const head = spawnSync('git', ['-C', dir, 'rev-parse', 'HEAD'], { encoding: 'utf8' }).stdout.trim()
  if (head !== commit) throw new Error(`Commit verification failed for ${url}: expected ${commit}, got ${head}`)
}

mkdirSync(dlDir, { recursive: true })
mkdirSync(extDir, { recursive: true })

for (const dep of GIT_DEPS) {
  const dst = join(extDir, dep.name)
  if (existsSync(join(dst, 'CMakeLists.txt'))) {
    const head = spawnSync('git', ['-C', dst, 'rev-parse', 'HEAD'], { encoding: 'utf8' }).stdout.trim()
    if (head === dep.commit) continue
  }
  console.log(`Fetching pinned ${dep.name} @ ${dep.commit}...`)
  runGitCheckout(dst, dep.url, dep.commit)
}

for (const dep of ARCHIVE_DEPS) {
  const dst = join(extDir, dep.name)
  if (existsSync(join(dst, 'CMakeLists.txt'))) continue
  const arcPath = join(dlDir, dep.file)
  if (!existsSync(arcPath)) {
    let fetched = false
    for (let attempt = 1; attempt <= 2; attempt++) {
      try {
        console.log(`Downloading ${dep.file}...`)
        const res = await fetch(dep.url, {
          headers: { 'User-Agent': 'SuKey-NativeFetch/0.1' },
          redirect: 'follow',
          signal: AbortSignal.timeout(120000),
        })
        if (!res.ok) throw new Error(`HTTP ${res.status}`)
        writeFileSync(arcPath, Buffer.from(await res.arrayBuffer()))
        fetched = true
        break
      } catch (err) {
        if (attempt === 2 && dep.gitFallbackUrl) {
          console.log(`Archive download timed out; falling back to verified git commit for ${dep.name}...`)
          runGitCheckout(dst, dep.gitFallbackUrl, dep.gitCommit)
        } else if (attempt === 2) {
          throw err
        }
      }
    }
    if (!fetched && existsSync(join(dst, 'CMakeLists.txt'))) continue
  }
  const sha = createHash('sha256').update(readFileSync(arcPath)).digest('hex')
  if (sha !== dep.sha256) {
    rmSync(arcPath, { force: true })
    throw new Error(`SHA-256 mismatch for ${dep.file}: expected ${dep.sha256}, got ${sha}`)
  }
  rmSync(dst, { recursive: true, force: true })
  const unp = join(extDir, dep.unpackedName)
  rmSync(unp, { recursive: true, force: true })
  spawnSync('tar', ['-xf', arcPath, '-C', extDir], { stdio: 'inherit' })
  if (!existsSync(join(unp, 'CMakeLists.txt'))) {
    throw new Error(`Extraction failed for ${dep.file}`)
  }
  renameSync(unp, dst)
}
console.log('All native C++ source dependencies verified.')
