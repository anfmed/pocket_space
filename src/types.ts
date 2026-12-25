export type AppCategory =
  | 'Messaging'
  | 'Social'
  | 'Games'
  | 'Productivity'
  | 'Media'
  | 'Finance'
  | 'Utilities';

export type WorkspaceTab = 'workspace' | 'store' | 'apps' | 'isolation';

export type SystemAppId = 'playstore' | 'files' | 'browser' | 'settings';

export type AppGlyphKey =
  | 'playstore'
  | 'files'
  | 'browser'
  | 'settings'
  | 'whatsapp'
  | 'telegram'
  | 'signal'
  | 'discord'
  | 'instagram'
  | 'tiktok'
  | 'threads'
  | 'reddit'
  | 'spotify'
  | 'youtube'
  | 'netflix'
  | 'capcut'
  | 'notion'
  | 'drive'
  | 'keep'
  | 'slack'
  | 'clash'
  | 'freefire'
  | 'roblox'
  | 'chess'
  | 'paypal'
  | 'wise'
  | 'chrome'
  | 'proton'
  | 'custom';

export interface AppPermissions {
  camera: boolean;
  microphone: boolean;
  location: boolean;
  storage: boolean;
  contacts: boolean;
  notifications: boolean;
}

export interface CatalogApp {
  id: string;
  name: string;
  packageId: string;
  developer: string;
  category: AppCategory;
  version: string;
  sizeMB: number;
  rating: number;
  downloads: string;
  description: string;
  whatsNew: string;
  accentColor: string;
  iconBg: string;
  glyph: AppGlyphKey;
  featured?: boolean;
  ageRating: string;
  defaultPermissions: AppPermissions;
}

export interface InstalledAppRecord {
  appId: string;
  packageId: string;
  name: string;
  developer: string;
  category: AppCategory;
  version: string;
  sizeMB: number;
  cacheMB: number;
  dataMB: number;
  installedAt: string;
  lastOpenedAt?: string;
  source: 'playstore' | 'sideload';
  accentColor: string;
  iconBg: string;
  glyph: AppGlyphKey;
  permissions: AppPermissions;
  isFrozen?: boolean;
  /** Lightweight isolated per-space app state (notes, chats, bookmarks, saved state) */
  sandboxNotes?: string[];
  sandboxMessages?: { id: string; sender: 'me' | 'peer'; text: string; time: string }[];
}

export interface VirtualFileItem {
  id: string;
  name: string;
  path: '/Download' | '/DCIM' | '/Documents' | '/Android/obb';
  type: 'apk' | 'image' | 'doc' | 'data';
  sizeMB: number;
  modifiedAt: string;
  packageHint?: string;
}

export interface IsolationConfig {
  isolateStorage: boolean;
  isolateClipboard: boolean;
  hideHostApps: boolean;
  separateGoogleServices: boolean;
  blockHostContacts: boolean;
  virtualRegion: string;
  deviceModel: string;
  androidVersion: string;
  requirePinOnOpen: boolean;
  pinCode: string;
}

export interface ActivityEntry {
  id: string;
  action: string;
  detail: string;
  timestamp: string;
}

export interface VirtualSpace {
  id: string;
  name: string;
  purpose: string;
  wallpaperUrl: string;
  wallpaperId: string;
  accentColor: string;
  googleAccount: string | null;
  playServicesReady: boolean;
  createdAt: string;
  storageQuotaGB: number;
  isolation: IsolationConfig;
  installedApps: InstalledAppRecord[];
  files: VirtualFileItem[];
  browserHistory: { id: string; title: string; url: string; visitedAt: string }[];
  activity: ActivityEntry[];
}

export interface InstallJob {
  spaceId: string;
  appId: string;
  name: string;
  phase: 'downloading' | 'verifying' | 'installing';
  progress: number;
}
