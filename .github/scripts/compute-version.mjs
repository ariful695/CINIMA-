import fs from 'node:fs';
import { execSync } from 'node:child_process';

function appendOutput(key, value) {
  const outPath = process.env.GITHUB_OUTPUT;
  const str = String(value ?? '');
  if (outPath) {
    if (str.includes('\n')) {
      const delim = `EOF_${key}_${Date.now()}`;
      fs.appendFileSync(outPath, `${key}<<${delim}\n${str}\n${delim}\n`);
    } else {
      fs.appendFileSync(outPath, `${key}=${str}\n`);
    }
  }
}

let existingConfig = {};
try {
  if (fs.existsSync('update.json')) {
    existingConfig = JSON.parse(fs.readFileSync('update.json', 'utf8'));
  }
} catch {
  existingConfig = {};
}

let gradleVersionCode = 3;
let gradleVersionName = '1.2.0';
try {
  const gradleText = fs.readFileSync('native-android/app/build.gradle.kts', 'utf8');
  const vcMatch = gradleText.match(/versionCode\s*=\s*(?:ciVersionCode\s*\?:\s*)?(\d+)/);
  if (vcMatch) gradleVersionCode = Number(vcMatch[1]) || 3;
  const vnMatch = gradleText.match(/versionName\s*=\s*(?:ciVersionName\s*\?:\s*)?"([^"]+)"/);
  if (vnMatch) gradleVersionName = vnMatch[1];
} catch {
  // Keep defaults
}

const existingCode = Number(existingConfig.latestVersionCode) || 0;
const runNumber = Number(process.env.GITHUB_RUN_NUMBER) || 1;

// An explicit versionCode is used for controlled rebuilds from a known source snapshot.
// It must be a positive integer and newer than the currently published build.
const inputVersionCodeRaw = (process.env.INPUT_VERSION_CODE || '').trim();
let nextVersionCode;
if (inputVersionCodeRaw) {
  if (!/^\\d+$/.test(inputVersionCodeRaw)) {
    throw new Error(`Invalid versionCode override: ${inputVersionCodeRaw}`);
  }
  nextVersionCode = Number(inputVersionCodeRaw);
  if (!Number.isSafeInteger(nextVersionCode) || nextVersionCode <= existingCode) {
    throw new Error(`versionCode override must be a positive integer greater than published versionCode ${existingCode}`);
  }
} else {
  // Strictly monotonically increasing versionCode for automatic releases.
  nextVersionCode = Math.max(existingCode + 1, gradleVersionCode + 1, 10 + runNumber);
}

// Determine versionName
const inputVersionName = (process.env.INPUT_VERSION_NAME || '').trim();
let nextVersionName = inputVersionName;
if (!nextVersionName) {
  const baseParts = String(existingConfig.latestVersion || gradleVersionName || '1.2.0')
    .replace(/^v/i, '')
    .split('.');
  const major = Number(baseParts[0]) || 1;
  const minor = Number(baseParts[1]) || 2;
  nextVersionName = `${major}.${minor}.${nextVersionCode}`;
}

// Minimum supported versionCode (keeps existing floor unless overridden)
const inputMinSupported = Number(process.env.INPUT_MIN_SUPPORTED_VERSION_CODE);
const minSupportedVersionCode =
  Number.isFinite(inputMinSupported) && inputMinSupported > 0
    ? inputMinSupported
    : Number(existingConfig.minimumSupportedVersionCode) || 1;

const forceUpdate =
  String(process.env.INPUT_FORCE_UPDATE || '').toLowerCase() === 'true' ||
  nextVersionCode <= 0; // forceUpdate flag from workflow_dispatch

let releaseNotes = (process.env.INPUT_RELEASE_NOTES || '').trim();
if (!releaseNotes) {
  try {
    const log = execSync('git log -n 5 --pretty=format:"%s"', { encoding: 'utf8' })
      .split('\n')
      .map((s) => s.trim())
      .filter((s) => s && !s.includes('[skip ci]'));
    if (log.length > 0) {
      releaseNotes = log.map((line) => `• ${line}`).join('\n');
    }
  } catch {
    releaseNotes = '';
  }
}
if (!releaseNotes) {
  releaseNotes = 'Performance improvements, stream provider updates, and stability fixes.';
}

const tagName = `v${nextVersionName}-${nextVersionCode}`;

console.log(`Computed build version: ${nextVersionName} (versionCode=${nextVersionCode}, minSupported=${minSupportedVersionCode}, tag=${tagName})`);

appendOutput('version_code', nextVersionCode);
appendOutput('version_name', nextVersionName);
appendOutput('min_supported_version_code', minSupportedVersionCode);
appendOutput('force_update', forceUpdate ? 'true' : 'false');
appendOutput('tag_name', tagName);
appendOutput('release_notes', releaseNotes);
