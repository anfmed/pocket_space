import { DEFAULT_SPACES } from '../data/catalog';
import { VirtualSpace } from '../types';

const STORAGE_KEY = 'pocketspace_virtual_containers_v1';
const THEME_KEY = 'pocketspace_theme_v1';

export function loadSpaces(): VirtualSpace[] {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return DEFAULT_SPACES;
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed) || parsed.length === 0) {
      return DEFAULT_SPACES;
    }
    return parsed as VirtualSpace[];
  } catch {
    return DEFAULT_SPACES;
  }
}

export function saveSpaces(spaces: VirtualSpace[]): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(spaces));
  } catch {
    // Ignore storage quota errors gracefully
  }
}

export function loadTheme(): 'light' | 'dark' {
  try {
    const raw = localStorage.getItem(THEME_KEY);
    if (raw === 'dark' || raw === 'light') return raw;
  } catch {
    // ignore
  }
  return 'light';
}

export function saveTheme(theme: 'light' | 'dark'): void {
  try {
    localStorage.setItem(THEME_KEY, theme);
  } catch {
    // ignore
  }
}

export function getSpaceStorageMB(space: VirtualSpace): {
  appsMB: number;
  dataMB: number;
  cacheMB: number;
  filesMB: number;
  systemMB: number;
  totalMB: number;
} {
  const appsMB = space.installedApps.reduce((sum, app) => sum + app.sizeMB, 0);
  const dataMB = space.installedApps.reduce((sum, app) => sum + app.dataMB, 0);
  const cacheMB = space.installedApps.reduce((sum, app) => sum + app.cacheMB, 0);
  const filesMB = space.files.reduce((sum, f) => sum + f.sizeMB, 0);
  const systemMB = 285; // Base virtual runtime + pre-installed Play Store core
  const totalMB = appsMB + dataMB + cacheMB + filesMB + systemMB;
  return {
    appsMB: Math.round(appsMB),
    dataMB: Math.round(dataMB),
    cacheMB: Math.round(cacheMB),
    filesMB: Math.round(filesMB * 10) / 10,
    systemMB,
    totalMB: Math.round(totalMB),
  };
}

export function formatStorage(mb: number): string {
  if (mb >= 1024) {
    return `${(mb / 1024).toFixed(2)} GB`;
  }
  return `${Math.round(mb)} MB`;
}

export function formatTimeNow(): string {
  const d = new Date();
  const hh = String(d.getHours()).padStart(2, '0');
  const mm = String(d.getMinutes()).padStart(2, '0');
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(
    d.getDate()
  ).padStart(2, '0')} ${hh}:${mm}`;
}

export function formatShortClock(): string {
  const d = new Date();
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

export function exportSpaceToJson(space: VirtualSpace): void {
  const blob = new Blob([JSON.stringify(space, null, 2)], {
    type: 'application/json',
  });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = `${space.name.toLowerCase().replace(/\s+/g, '-')}-backup.json`;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}
