// SPDX-License-Identifier: GPL-3.0-only
// Builds host native sukey_rime_jni + sukey_dict_compiler and precompiles offline Rime binary dictionaries.
import { spawnSync } from 'node:child_process'
import { copyFileSync, existsSync, mkdirSync, readdirSync, rmSync } from 'node:fs'
import { homedir, platform } from 'node:os'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const repoRoot = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const isWin = platform() === 'win32'

// 1. Ensure locked native C++ source dependencies are fetched & verified.
const fetchRes = spawnSync(process.execPath, [join(repoRoot, 'tools', 'fetch-native-deps.mjs')], {
  stdio: 'inherit',
})
if (fetchRes.status !== 0) process.exit(fetchRes.status ?? 1)

function detectAndroidSdk() {
  if (process.env.ANDROID_HOME && existsSync(process.env.ANDROID_HOME)) return process.env.ANDROID_HOME
  if (process.env.ANDROID_SDK_ROOT && existsSync(process.env.ANDROID_SDK_ROOT)) return process.env.ANDROID_SDK_ROOT
  const candidates = isWin
    ? [process.env.LOCALAPPDATA ? join(process.env.LOCALAPPDATA, 'Android', 'Sdk') : '']
    : [join(homedir(), 'Android', 'Sdk'), join(homedir(), 'Library', 'Android', 'sdk')]
  return candidates.find(p => p && existsSync(p)) || ''
}

function findCmakeAndNinja() {
  const sdk = detectAndroidSdk()
  if (sdk) {
    const cmakeRoot = join(sdk, 'cmake')
    if (existsSync(cmakeRoot)) {
      const versions = readdirSync(cmakeRoot).sort().reverse()
      for (const v of versions) {
        const binDir = join(cmakeRoot, v, 'bin')
        const cmake = join(binDir, isWin ? 'cmake.exe' : 'cmake')
        const ninja = join(binDir, isWin ? 'ninja.exe' : 'ninja')
        if (existsSync(cmake) && existsSync(ninja)) return { cmake, ninja }
      }
    }
  }
  return { cmake: 'cmake', ninja: 'ninja' }
}

function detectJavaHome() {
  if (process.env.JAVA_HOME && existsSync(process.env.JAVA_HOME)) return process.env.JAVA_HOME
  const r = spawnSync('java', ['-XshowSettings:properties', '-version'], { encoding: 'utf8' })
  const combined = (r.stdout || '') + '\n' + (r.stderr || '')
  const m = combined.match(/^\s*java\.home\s*=\s*(.+)$/m)
  if (m) {
    const home = m[1].trim()
    if (existsSync(join(home, 'include'))) return home
    const parent = resolve(home, '..')
    if (existsSync(join(parent, 'include'))) return parent
  }
  return ''
}

function findVcVars64() {
  if (!isWin) return ''
  const pf86 = process.env['ProgramFiles(x86)']
  if (!pf86) return ''
  const vswhere = join(pf86, 'Microsoft Visual Studio', 'Installer', 'vswhere.exe')
  if (!existsSync(vswhere)) return ''
  const r = spawnSync(vswhere, ['-latest', '-products', '*', '-property', 'installationPath'], {
    encoding: 'utf8',
  })
  const vsPath = r.stdout.trim()
  if (!vsPath) return ''
  const vcvars = join(vsPath, 'VC', 'Auxiliary', 'Build', 'vcvars64.bat')
  return existsSync(vcvars) ? vcvars : ''
}

function runCommand(cmdLine) {
  const jHome = detectJavaHome() || process.env.JAVA_HOME || ''
  if (isWin) {
    const vcvars = findVcVars64()
    const full = vcvars ? `call "${vcvars}" >nul && ${cmdLine}` : cmdLine
    const r = spawnSync('cmd.exe', ['/d', '/s', '/c', `"${full}"`], {
      cwd: repoRoot,
      env: { ...process.env, JAVA_HOME: jHome },
      stdio: 'inherit',
      windowsVerbatimArguments: true,
    })
    if (r.status !== 0) throw new Error(`Command failed (${r.status}): ${cmdLine}`)
  } else {
    const r = spawnSync('sh', ['-c', cmdLine], {
      cwd: repoRoot,
      env: { ...process.env, JAVA_HOME: jHome },
      stdio: 'inherit',
    })
    if (r.status !== 0) throw new Error(`Command failed (${r.status}): ${cmdLine}`)
  }
}

const { cmake, ninja } = findCmakeAndNinja()
const cppSrcDir = join(repoRoot, 'android', 'app', 'src', 'main', 'cpp')
const hostBuildDir = join(repoRoot, 'android', 'app', 'build', 'host-native')
const nativeSrcDir = join(repoRoot, 'android', 'app', 'build', 'native-src', 'extracted')
const javaHome = detectJavaHome()

mkdirSync(hostBuildDir, { recursive: true })

const javaArg = javaHome ? ` -DJAVA_HOME="${javaHome.replaceAll('\\', '/')}"` : ''
runCommand(
  `"${cmake}" -S "${cppSrcDir}" -B "${hostBuildDir}" -G Ninja` +
    ` -DCMAKE_MAKE_PROGRAM="${ninja}"` +
    ` -DCMAKE_BUILD_TYPE=Release` +
    ` -DSUKEY_BUILD_HOST_TOOLS=ON` +
    ` -DSUKEY_NATIVE_SRC_DIR="${nativeSrcDir.replaceAll('\\', '/')}"` +
    javaArg
)
runCommand(`"${cmake}" --build "${hostBuildDir}" --target sukey_dict_compiler sukey_rime_jni`)

const compilerBin = join(hostBuildDir, isWin ? 'sukey_dict_compiler.exe' : 'sukey_dict_compiler')
const jniLib = join(hostBuildDir, isWin ? 'sukey_rime_jni.dll' : (platform() === 'darwin' ? 'libsukey_rime_jni.dylib' : 'libsukey_rime_jni.so'))
if (!existsSync(compilerBin) || !existsSync(jniLib)) {
  throw new Error('Expected host native artifacts were not produced')
}

// 2. Stage schemas + dictionary source and precompile binary Rime assets.
const workRoot = join(repoRoot, 'android', 'app', 'build', 'rime-compile-work')
const workShared = join(workRoot, 'shared')
const workUser = join(workRoot, 'user')
rmSync(workRoot, { recursive: true, force: true })
mkdirSync(workShared, { recursive: true })
mkdirSync(workUser, { recursive: true })

const schemasDir = join(repoRoot, 'android', 'app', 'src', 'main', 'assets', 'schemas')
for (const file of readdirSync(schemasDir)) {
  if (file.endsWith('.yaml')) {
    copyFileSync(join(schemasDir, file), join(workShared, file))
  }
}
copyFileSync(
  join(repoRoot, 'data', 'dictionaries', 'pinyin-simp', 'pinyin_simp.dict.yaml'),
  join(workShared, 'pinyin_simp.dict.yaml')
)

const openccSrcDictDir = join(nativeSrcDir, 'opencc', 'data', 'dictionary')
const compRes = spawnSync(compilerBin, [workShared, workUser, openccSrcDictDir], { stdio: 'inherit' })
if (compRes.status !== 0) {
  throw new Error(`sukey_dict_compiler failed with exit code ${compRes.status}`)
}

// 3. Copy only precompiled runtime files into generated/rimeAssets/rime/{build,opencc}/ for APK & JUnit tests.
const outRimeRoot = join(repoRoot, 'android', 'app', 'build', 'generated', 'rimeAssets', 'rime')
const outRimeBuild = join(outRimeRoot, 'build')
const outRimeOpencc = join(outRimeRoot, 'opencc')
rmSync(join(repoRoot, 'android', 'app', 'build', 'generated', 'rimeAssets'), { recursive: true, force: true })
mkdirSync(outRimeBuild, { recursive: true })
mkdirSync(outRimeOpencc, { recursive: true })

const compiledDir = join(workShared, 'build')
for (const file of readdirSync(compiledDir)) {
  if (file.endsWith('.bin') || file.endsWith('.yaml')) {
    copyFileSync(join(compiledDir, file), join(outRimeBuild, file))
  }
}

const compiledOpenccDir = join(workShared, 'opencc')
for (const file of readdirSync(compiledOpenccDir)) {
  if (file.endsWith('.ocd2') || file.endsWith('.json')) {
    copyFileSync(join(compiledOpenccDir, file), join(outRimeOpencc, file))
  }
}
console.log('Host native JNI library, precompiled Rime assets, and OpenCC dictionaries are ready.')
