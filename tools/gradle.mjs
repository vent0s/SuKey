// SPDX-License-Identifier: GPL-3.0-only
// Pure-text Gradle bootstrap so the repository contains zero binary wrapper JARs.
import { createHash } from 'node:crypto'
import { spawnSync } from 'node:child_process'
import { existsSync, mkdirSync, rmSync, writeFileSync, readFileSync } from 'node:fs'
import { homedir, platform } from 'node:os'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const GRADLE_VERSION = '8.11.1'
const GRADLE_URLS = [
  `https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip`,
  `https://mirrors.cloud.tencent.com/gradle/gradle-${GRADLE_VERSION}-bin.zip`,
]
const GRADLE_SHA256 = 'f397b287023acdba1e9f6fc5ea72d22dd63669d59ed4a289a29b1a76eee151c6'

const repoRoot = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const distRoot = join(repoRoot, '.gradle', 'wrapper-dist')
const gradleHome = join(distRoot, `gradle-${GRADLE_VERSION}`)
const isWin = platform() === 'win32'
const gradleBin = join(gradleHome, 'bin', isWin ? 'gradle.bat' : 'gradle')

async function ensureGradle() {
  if (existsSync(gradleBin)) return
  mkdirSync(distRoot, { recursive: true })
  const zipPath = join(distRoot, `gradle-${GRADLE_VERSION}-bin.zip`)
  if (!existsSync(zipPath)) {
    console.log(`Downloading Gradle ${GRADLE_VERSION}...`)
    let downloaded = false
    for (const url of GRADLE_URLS) {
      const r = spawnSync('curl', ['-fSL', '--retry', '2', '--connect-timeout', '25', '-o', zipPath, url], {
        stdio: 'inherit',
      })
      if (r.status === 0 && existsSync(zipPath)) {
        downloaded = true
        break
      }
      rmSync(zipPath, { force: true })
    }
    if (!downloaded) throw new Error(`Failed to download Gradle ${GRADLE_VERSION}`)
  }
  const actual = createHash('sha256').update(readFileSync(zipPath)).digest('hex')
  if (actual !== GRADLE_SHA256) {
    rmSync(zipPath, { force: true })
    throw new Error(`Gradle SHA-256 mismatch: expected ${GRADLE_SHA256}, got ${actual}`)
  }
  const r = spawnSync('tar', ['-xf', zipPath, '-C', distRoot], { stdio: 'inherit' })
  if (r.status !== 0) throw new Error('Failed to extract Gradle archive with tar')
}

function detectAndroidSdk() {
  if (process.env.ANDROID_HOME && existsSync(process.env.ANDROID_HOME)) return process.env.ANDROID_HOME
  if (process.env.ANDROID_SDK_ROOT && existsSync(process.env.ANDROID_SDK_ROOT)) return process.env.ANDROID_SDK_ROOT
  const candidates = isWin
    ? [process.env.LOCALAPPDATA ? join(process.env.LOCALAPPDATA, 'Android', 'Sdk') : '']
    : [join(homedir(), 'Android', 'Sdk'), join(homedir(), 'Library', 'Android', 'sdk')]
  return candidates.find(p => p && existsSync(p)) || ''
}

function getJavaMajor(javaExe) {
  const r = spawnSync(javaExe, ['-XshowSettings:properties', '-version'], { encoding: 'utf8' })
  if (r.status !== 0) return { major: 0, home: '' }
  const combined = (r.stdout || '') + '\n' + (r.stderr || '')
  const verMatch = combined.match(/^\s*java\.specification\.version\s*=\s*(\d+)/m)
  const homeMatch = combined.match(/^\s*java\.home\s*=\s*(.+)$/m)
  const major = verMatch ? Number(verMatch[1]) : 0
  let home = homeMatch ? homeMatch[1].trim() : ''
  if (home && !existsSync(join(home, 'bin', isWin ? 'javac.exe' : 'javac'))) {
    const parent = resolve(home, '..')
    if (existsSync(join(parent, 'bin', isWin ? 'javac.exe' : 'javac'))) home = parent
  }
  return { major, home }
}

function detectJavaHome() {
  if (process.env.JAVA_HOME && existsSync(process.env.JAVA_HOME)) {
    const envJava = join(process.env.JAVA_HOME, 'bin', isWin ? 'java.exe' : 'java')
    if (existsSync(envJava) && getJavaMajor(envJava).major >= 17) {
      return process.env.JAVA_HOME
    }
  }
  const pathJava = getJavaMajor('java')
  if (pathJava.major >= 17 && pathJava.home) return pathJava.home
  return process.env.JAVA_HOME || ''
}

await ensureGradle()
const env = { ...process.env }
const jHome = detectJavaHome()
if (jHome) env.JAVA_HOME = jHome
const sdk = detectAndroidSdk()
if (sdk) {
  env.ANDROID_HOME = sdk
  env.ANDROID_SDK_ROOT = sdk
}
const args = process.argv.slice(2)
const res = isWin
  ? spawnSync('cmd.exe', ['/d', '/s', '/c', `""${gradleBin}" ${args.map(a => `"${a}"`).join(' ')}"`], {
      cwd: join(repoRoot, 'android'),
      env,
      stdio: 'inherit',
      windowsVerbatimArguments: true,
    })
  : spawnSync(gradleBin, args, { cwd: join(repoRoot, 'android'), env, stdio: 'inherit' })
process.exit(res.status ?? 1)
