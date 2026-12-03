import { AudioOutputCategory, AudioOutputDevice } from '../types/music';

export interface AudioOutputScanResult {
  devices: AudioOutputDevice[];
  activeDevice: AudioOutputDevice;
  externalDevice: AudioOutputDevice | null;
  hasExternalAudio: boolean;
  labelsHidden: boolean;
  canSwitchSink: boolean;
  canSelectAudioOutput: boolean;
  canWebBluetooth: boolean;
}

const BLUETOOTH_PATTERN =
  /\b(bluetooth|a2dp|hfp|hsp|avrcp|hands[- ]?free|airpods|galaxy\s*buds|buds|earbuds|tws|bt[-_\s]?\d*|wh-\d+|wf-\d+|jbl|bose|beats|anker|soundcore|boat|oneplus|realme|redmi|skullcandy|marshall|sennheiser|jabra|harman|bang\s*&\s*olufsen|sony\s*(wh|wf|xb|srs|ult)|wireless\s*(audio|head|speaker|ear)|car\s*audio|uconnect|carplay)\b/i;

const EXTERNAL_SYSTEM_PATTERN =
  /\b(usb|dac|hdmi|displayport|dp[-_\s]?\d*|spdif|optical|toslink|coax|line[- ]?out|soundbar|home\s*theat(er|re)|avr|receiver|amplifier|subwoofer|studio\s*monitor|external|aux|scarlett|focusrite|behringer|yamaha|denon|onkyo|sonos|marantz|klipsch|echo|alexa|dock|realtek\s*usb|audioengine)\b/i;

const WIRED_PATTERN =
  /\b(headphone|headphones|headset|wired|3\.5\s*mm|earphone|earphones|earpiece|analog)\b/i;

const SPEAKER_FALLBACK: AudioOutputDevice = {
  deviceId: 'default',
  label: 'Phone Speaker',
  category: 'speaker',
  isExternal: false,
  isDefault: true,
  source: 'media-devices',
};

export function classifyAudioDevice(rawLabel: string, deviceId: string): {
  category: AudioOutputCategory;
  isExternal: boolean;
  cleanLabel: string;
} {
  const trimmed = (rawLabel || '').trim();
  const cleanLabel = trimmed
    .replace(/^default\s*-\s*/i, '')
    .replace(/^communications\s*-\s*/i, '')
    .trim();

  if (!trimmed) {
    return {
      category: 'speaker',
      isExternal: false,
      cleanLabel: deviceId === 'default' ? 'System Audio Output' : 'Audio Output',
    };
  }

  if (BLUETOOTH_PATTERN.test(cleanLabel) || BLUETOOTH_PATTERN.test(trimmed)) {
    return { category: 'bluetooth', isExternal: true, cleanLabel };
  }

  if (EXTERNAL_SYSTEM_PATTERN.test(cleanLabel) || EXTERNAL_SYSTEM_PATTERN.test(trimmed)) {
    return { category: 'external', isExternal: true, cleanLabel };
  }

  if (WIRED_PATTERN.test(cleanLabel) || WIRED_PATTERN.test(trimmed)) {
    return { category: 'wired', isExternal: true, cleanLabel };
  }

  return {
    category: 'speaker',
    isExternal: false,
    cleanLabel: cleanLabel || 'Phone Speaker',
  };
}

export function getDeviceCapabilities() {
  const nav = typeof navigator !== 'undefined' ? (navigator as any) : null;
  const mediaDevices = nav?.mediaDevices;
  const audioProto = typeof HTMLAudioElement !== 'undefined' ? HTMLAudioElement.prototype : null;

  return {
    hasMediaDevices: Boolean(mediaDevices?.enumerateDevices),
    canSelectAudioOutput: Boolean(typeof mediaDevices?.selectAudioOutput === 'function'),
    canSwitchSink: Boolean(audioProto && typeof (audioProto as any).setSinkId === 'function'),
    canWebBluetooth: Boolean(nav?.bluetooth && typeof nav.bluetooth.requestDevice === 'function'),
  };
}

export async function scanAudioOutputs(options?: {
  selectedSinkId?: string;
}): Promise<AudioOutputScanResult> {
  const caps = getDeviceCapabilities();
  const devices: AudioOutputDevice[] = [];
  const seenLabels = new Set<string>();
  let labelsHidden = false;

  if (caps.hasMediaDevices) {
    try {
      const mediaList = await navigator.mediaDevices.enumerateDevices();
      const outputs = mediaList.filter((d) => d.kind === 'audiooutput');
      const inputs = mediaList.filter((d) => d.kind === 'audioinput');

      if (mediaList.length > 0 && mediaList.every((d) => !d.label)) {
        labelsHidden = true;
      }

      for (const out of outputs) {
        const info = classifyAudioDevice(out.label, out.deviceId);
        const key = `${out.deviceId}-${info.cleanLabel.toLowerCase()}`;
        if (!seenLabels.has(key)) {
          seenLabels.add(key);
          devices.push({
            deviceId: out.deviceId || 'default',
            label: info.cleanLabel,
            category: info.category,
            isExternal: info.isExternal,
            isDefault: out.deviceId === 'default',
            source: 'media-devices',
          });
        }
      }

      // On Android Chrome, connected Bluetooth headsets/speakers often surface via audioinput labels
      // even when audiooutput only exposes 'default'. Use labeled external audioinput as hardware presence indicator.
      for (const inp of inputs) {
        if (!inp.label) continue;
        const info = classifyAudioDevice(inp.label, inp.deviceId);
        if (info.isExternal) {
          const alreadyListed = devices.some(
            (d) =>
              d.label.toLowerCase() === info.cleanLabel.toLowerCase() ||
              (d.isExternal && d.label.toLowerCase().includes(info.cleanLabel.toLowerCase()))
          );
          if (!alreadyListed) {
            devices.push({
              deviceId: 'default',
              label: info.cleanLabel,
              category: info.category,
              isExternal: true,
              isDefault: false,
              source: 'media-devices',
            });
          }
        }
      }
    } catch {
      // Ignore permission errors during passive scan
    }
  }

  // Check already-permitted Web Bluetooth devices if browser supports bluetooth.getDevices()
  try {
    const nav = navigator as any;
    if (nav?.bluetooth && typeof nav.bluetooth.getDevices === 'function') {
      const btDevices: any[] = await nav.bluetooth.getDevices();
      for (const bt of btDevices) {
        const name = (bt?.name || '').trim();
        if (!name) continue;
        const alreadyListed = devices.some(
          (d) => d.label.toLowerCase() === name.toLowerCase()
        );
        if (!alreadyListed) {
          devices.push({
            deviceId: `bt-${bt.id || name}`,
            label: name,
            category: 'bluetooth',
            isExternal: true,
            isDefault: false,
            source: 'web-bluetooth',
          });
        }
      }
    }
  } catch {
    // Ignore when Web Bluetooth permissions-policy restricts access
  }

  if (devices.length === 0) {
    devices.push(SPEAKER_FALLBACK);
  }

  const externalDevice =
    devices.find((d) => d.category === 'bluetooth') ||
    devices.find((d) => d.category === 'external') ||
    devices.find((d) => d.category === 'wired') ||
    null;

  const preferredSinkId = options?.selectedSinkId;
  const activeDevice =
    (preferredSinkId && devices.find((d) => d.deviceId === preferredSinkId)) ||
    devices.find((d) => d.isDefault && d.isExternal) ||
    externalDevice ||
    devices.find((d) => d.isDefault) ||
    devices[0] ||
    SPEAKER_FALLBACK;

  return {
    devices,
    activeDevice,
    externalDevice,
    hasExternalAudio: Boolean(externalDevice),
    labelsHidden,
    canSwitchSink: caps.canSwitchSink,
    canSelectAudioOutput: caps.canSelectAudioOutput,
    canWebBluetooth: caps.canWebBluetooth,
  };
}

export async function detectAudioOutputsWithUserPrompt(): Promise<{
  selectedDeviceId?: string;
  scan: AudioOutputScanResult;
}> {
  const nav = typeof navigator !== 'undefined' ? (navigator as any) : null;
  let selectedDeviceId: string | undefined;

  // 1. Try native Audio Output Picker API (Chrome 110+)
  if (nav?.mediaDevices && typeof nav.mediaDevices.selectAudioOutput === 'function') {
    try {
      const picked: MediaDeviceInfo = await nav.mediaDevices.selectAudioOutput();
      if (picked?.deviceId) {
        selectedDeviceId = picked.deviceId;
      }
    } catch {
      // User dismissed or API unavailable -> fall back to permission scan below
    }
  }

  // 2. If labels are still hidden, briefly request mic permission solely to unlock MediaDevices hardware labels,
  //    then immediately stop all microphone tracks.
  if (!selectedDeviceId && nav?.mediaDevices?.getUserMedia) {
    try {
      const preScan = await scanAudioOutputs();
      if (preScan.labelsHidden) {
        const stream: MediaStream = await nav.mediaDevices.getUserMedia({ audio: true });
        stream.getTracks().forEach((t) => t.stop());
      }
    } catch {
      // Permission denied or no input device; proceed with passive scan
    }
  }

  const scan = await scanAudioOutputs({ selectedSinkId: selectedDeviceId });
  return { selectedDeviceId, scan };
}

export async function requestBluetoothAudioDevice(): Promise<{
  connectedName?: string;
  error?: string;
}> {
  const nav = typeof navigator !== 'undefined' ? (navigator as any) : null;
  if (!nav?.bluetooth || typeof nav.bluetooth.requestDevice !== 'function') {
    return { error: 'Web Bluetooth scanning is not supported in this browser.' };
  }

  try {
    const device = await nav.bluetooth.requestDevice({
      acceptAllDevices: true,
      optionalServices: ['battery_service', 'device_information'],
    });
    return { connectedName: device?.name || 'Bluetooth Sound System' };
  } catch (err: any) {
    if (err?.name === 'NotFoundError') {
      return { error: 'Bluetooth device selection cancelled.' };
    }
    return { error: err?.message || 'Unable to scan Bluetooth devices.' };
  }
}

export function subscribeAudioDeviceChanges(onChange: () => void): () => void {
  if (typeof window === 'undefined') return () => {};

  const mediaDevices = navigator?.mediaDevices;
  const handleDeviceChange = () => onChange();
  const handleVisibility = () => {
    if (document.visibilityState === 'visible') onChange();
  };

  try {
    mediaDevices?.addEventListener?.('devicechange', handleDeviceChange);
  } catch {
    // ignore
  }
  window.addEventListener('focus', handleDeviceChange);
  document.addEventListener('visibilitychange', handleVisibility);

  return () => {
    try {
      mediaDevices?.removeEventListener?.('devicechange', handleDeviceChange);
    } catch {
      // ignore
    }
    window.removeEventListener('focus', handleDeviceChange);
    document.removeEventListener('visibilitychange', handleVisibility);
  };
}
