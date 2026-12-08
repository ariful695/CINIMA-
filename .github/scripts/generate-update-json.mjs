import fs from 'node:fs';

const config = {
  appName: 'AVOPLAY',
  latestVersion: String(process.env.VERSION_NAME || '').trim(),
  latestVersionCode: Number(process.env.VERSION_CODE),
  minimumSupportedVersionCode: Number(process.env.MIN_SUPPORTED_VERSION_CODE) || 1,
  downloadUrl: String(process.env.DOWNLOAD_URL || '').trim(),
  sha256: String(process.env.APK_SHA256 || '').trim().toLowerCase(),
  fileSizeBytes: Number(process.env.APK_SIZE_BYTES) || 0,
  releaseNotes: String(process.env.RELEASE_NOTES || '').trim(),
  forceUpdate: String(process.env.FORCE_UPDATE || '').toLowerCase() === 'true',
  updatedAt: new Date().toISOString(),
};

if (!config.latestVersion || !Number.isInteger(config.latestVersionCode) || config.latestVersionCode <= 0) {
  throw new Error('Invalid version metadata for update.json generation');
}
if (!config.downloadUrl.startsWith('https://')) {
  throw new Error(`downloadUrl must be HTTPS, got: ${config.downloadUrl}`);
}
if (!/^[a-f0-9]{64}$/.test(config.sha256)) {
  throw new Error(`Invalid SHA-256 checksum: ${config.sha256}`);
}

const serialized = `${JSON.stringify(config, null, 2)}\n`;
fs.writeFileSync('update.json', serialized, 'utf8');
console.log('Generated update.json:\n' + serialized);
