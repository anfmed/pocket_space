import { useState } from 'react';
import {
  BatteryCharging,
  ChevronLeft,
  Circle,
  Lock,
  Plus,
  Square,
  Wifi,
} from 'lucide-react';
import { WALLPAPER_OPTIONS } from '../data/catalog';
import { CatalogApp, InstallJob, VirtualFileItem, VirtualSpace } from '../types';
import { formatShortClock } from '../utils/storage';
import { AppIcon } from './AppIcon';
import { PlayStoreView } from './PlayStoreView';
import {
  SandboxInstalledAppView,
  VirtualBrowserApp,
  VirtualFilesApp,
  VirtualSettingsApp,
} from './SandboxAppViews';

interface VirtualDeviceProps {
  space: VirtualSpace;
  activeAppId: string | null;
  installJobs: Record<string, InstallJob>;
  onOpenApp: (appId: string | null) => void;
  onInstallApp: (app: CatalogApp) => void;
  onUninstallApp: (appId: string) => void;
  onUpdateAccount: (email: string | null) => void;
  onOpenSideload: () => void;
  onExpandStore: () => void;
  onUpdateSpace: (updater: (s: VirtualSpace) => VirtualSpace) => void;
  onSendMessage: (appId: string, text: string) => void;
  onAddNote: (appId: string, text: string) => void;
  onRemoveNote: (appId: string, index: number) => void;
  onClearAppCache: (appId: string) => void;
  onClearAllCache: () => void;
  onResetSpace: () => void;
  onDeleteFile: (fileId: string) => void;
  onQuickInstallApk: (file: VirtualFileItem) => void;
  onVisitUrl: (title: string, url: string) => void;
  onClearHistory: () => void;
}

export function VirtualDevice({
  space,
  activeAppId,
  installJobs,
  onOpenApp,
  onInstallApp,
  onUninstallApp,
  onUpdateAccount,
  onOpenSideload,
  onExpandStore,
  onUpdateSpace,
  onSendMessage,
  onAddNote,
  onRemoveNote,
  onClearAppCache,
  onClearAllCache,
  onResetSpace,
  onDeleteFile,
  onQuickInstallApk,
  onVisitUrl,
  onClearHistory,
}: VirtualDeviceProps) {
  const [recentAppsOpen, setRecentAppsOpen] = useState(false);
  const [unlockedSpaceIds, setUnlockedSpaceIds] = useState<Record<string, boolean>>({});
  const [pinAttempt, setPinAttempt] = useState('');
  const [pinError, setPinError] = useState(false);

  const wallpaperMeta = WALLPAPER_OPTIONS.find((w) => w.id === space.wallpaperId);
  const isLightWallpaper = wallpaperMeta?.isLight ?? false;
  const isLocked =
    space.isolation.requirePinOnOpen && !unlockedSpaceIds[space.id];

  const activeInstalledApp =
    activeAppId &&
    !['playstore', 'files', 'browser', 'settings'].includes(activeAppId)
      ? space.installedApps.find((a) => a.appId === activeAppId) || null
      : null;

  const activeJobsCount = Object.values(installJobs).filter(
    (j) => j.spaceId === space.id
  ).length;

  const handlePinSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (pinAttempt === space.isolation.pinCode) {
      setUnlockedSpaceIds((prev) => ({ ...prev, [space.id]: true }));
      setPinAttempt('');
      setPinError(false);
    } else {
      setPinError(true);
    }
  };

  return (
    <div className="mx-auto w-full max-w-[368px] select-none">
      {/* Matte Aluminum Device Frame */}
      <div className="rounded-[40px] bg-[#16191F] p-[11px] shadow-[0_24px_60px_-16px_rgba(15,23,42,0.38)] ring-1 ring-white/10">
        {/* Inner Viewport Screen */}
        <div className="relative flex h-[690px] sm:h-[710px] w-full flex-col overflow-hidden rounded-[30px] bg-slate-900">
          {/* Status Bar */}
          <div
            className={`relative z-20 flex h-8 items-center justify-between px-5 text-[11px] font-semibold tabular-nums shrink-0 ${
              activeAppId && !isLocked
                ? 'bg-white text-slate-900 border-b border-slate-100 dark:bg-[#161B22] dark:text-slate-100 dark:border-slate-800'
                : isLightWallpaper
                ? 'bg-transparent text-slate-900'
                : 'bg-transparent text-white'
            }`}
          >
            <span>{formatShortClock()}</span>
            {/* Camera Punch Hole */}
            <div className="h-3.5 w-3.5 rounded-full bg-black/90 ring-1 ring-white/10" />
            <div className="flex items-center gap-1.5">
              <Wifi size={12} strokeWidth={2.4} />
              <BatteryCharging size={14} strokeWidth={2.2} />
            </div>
          </div>

          {/* Main Screen Content */}
          <div className="relative flex-1 min-h-0 overflow-hidden">
            {/* Wallpaper background when on home screen or locked */}
            {(!activeAppId || isLocked || recentAppsOpen) && (
              <>
                <img
                  src={space.wallpaperUrl}
                  alt={`${space.name} wallpaper`}
                  referrerPolicy="no-referrer"
                  className="absolute inset-0 h-full w-full object-cover"
                />
                <div
                  className={`absolute inset-0 ${
                    isLightWallpaper
                      ? 'bg-gradient-to-b from-white/25 via-transparent to-black/25'
                      : 'bg-gradient-to-b from-black/25 via-black/10 to-black/55'
                  }`}
                />
              </>
            )}

            {/* PIN Lock Screen */}
            {isLocked ? (
              <form
                onSubmit={handlePinSubmit}
                className="relative z-10 flex h-full flex-col items-center justify-center p-6 text-center backdrop-blur-md bg-black/45"
              >
                <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-white/15 text-white mb-3">
                  <Lock size={22} />
                </div>
                <div className="font-display text-base font-bold text-white">
                  {space.name} is locked
                </div>
                <p className="mt-1 text-xs text-slate-200/80">
                  Enter container PIN ({space.isolation.pinCode})
                </p>
                <input
                  type="password"
                  maxLength={6}
                  value={pinAttempt}
                  onChange={(e) => {
                    setPinAttempt(e.target.value);
                    setPinError(false);
                  }}
                  placeholder="PIN"
                  className="mt-4 w-36 rounded-xl border border-white/25 bg-white/15 px-4 py-2 text-center font-mono text-base tracking-[0.3em] text-white placeholder:text-white/50 focus:border-white focus:outline-none"
                />
                {pinError && (
                  <p className="mt-2 text-xs text-red-300">Incorrect PIN</p>
                )}
                <button
                  type="submit"
                  className="mt-4 rounded-lg bg-[#057A55] px-5 py-2 text-xs font-semibold text-white hover:bg-[#046C4E] cursor-pointer"
                >
                  Unlock space
                </button>
              </form>
            ) : recentAppsOpen ? (
              /* Recents Overview */
              <div className="relative z-10 flex h-full flex-col justify-between p-4 backdrop-blur-md bg-black/50">
                <div className="text-xs font-medium text-white/90">
                  Open in {space.name}
                </div>
                <div className="flex flex-col gap-2.5 overflow-y-auto clean-scroll my-3">
                  <button
                    type="button"
                    onClick={() => {
                      setRecentAppsOpen(false);
                      onOpenApp('playstore');
                    }}
                    className="flex items-center gap-3 rounded-2xl bg-white/95 p-3 text-left text-slate-900 shadow-lg cursor-pointer"
                  >
                    <AppIcon glyph="playstore" size="sm" />
                    <div>
                      <div className="text-sm font-semibold">Play Store</div>
                      <div className="text-[11px] text-slate-500">
                        Pre-installed · {space.googleAccount || 'Guest'}
                      </div>
                    </div>
                  </button>
                  {space.installedApps.slice(0, 4).map((app) => (
                    <button
                      key={app.appId}
                      type="button"
                      onClick={() => {
                        setRecentAppsOpen(false);
                        onOpenApp(app.appId);
                      }}
                      className="flex items-center gap-3 rounded-2xl bg-white/95 p-3 text-left text-slate-900 shadow-lg cursor-pointer"
                    >
                      <AppIcon glyph={app.glyph} bg={app.iconBg} size="sm" />
                      <div>
                        <div className="text-sm font-semibold">{app.name}</div>
                        <div className="text-[11px] text-slate-500">
                          Isolated session
                        </div>
                      </div>
                    </button>
                  ))}
                </div>
                <button
                  type="button"
                  onClick={() => {
                    setRecentAppsOpen(false);
                    onOpenApp(null);
                  }}
                  className="mx-auto rounded-lg bg-white/20 px-4 py-1.5 text-xs font-medium text-white hover:bg-white/30 cursor-pointer"
                >
                  Close overview
                </button>
              </div>
            ) : activeAppId === 'playstore' ? (
              <PlayStoreView
                space={space}
                compact
                installJobs={installJobs}
                onInstallApp={onInstallApp}
                onOpenApp={(id) => onOpenApp(id)}
                onUninstallApp={onUninstallApp}
                onUpdateAccount={onUpdateAccount}
                onOpenSideload={onOpenSideload}
                onExpandStore={onExpandStore}
              />
            ) : activeAppId === 'files' ? (
              <VirtualFilesApp
                space={space}
                onOpenSideload={onOpenSideload}
                onDeleteFile={onDeleteFile}
                onQuickInstallApk={onQuickInstallApk}
              />
            ) : activeAppId === 'browser' ? (
              <VirtualBrowserApp
                space={space}
                onVisitUrl={onVisitUrl}
                onClearHistory={onClearHistory}
              />
            ) : activeAppId === 'settings' ? (
              <VirtualSettingsApp
                space={space}
                onUpdateSpace={onUpdateSpace}
                onClearAllCache={onClearAllCache}
                onResetSpace={onResetSpace}
              />
            ) : activeInstalledApp ? (
              <SandboxInstalledAppView
                space={space}
                app={activeInstalledApp}
                onSendMessage={(text) => onSendMessage(activeInstalledApp.appId, text)}
                onAddNote={(text) => onAddNote(activeInstalledApp.appId, text)}
                onRemoveNote={(idx) => onRemoveNote(activeInstalledApp.appId, idx)}
                onClearAppCache={() => onClearAppCache(activeInstalledApp.appId)}
                onUninstall={() => {
                  onUninstallApp(activeInstalledApp.appId);
                  onOpenApp(null);
                }}
              />
            ) : (
              /* Virtual Space Home Screen */
              <div className="relative z-10 flex h-full flex-col justify-between px-4 pt-6 pb-4">
                <div className="space-y-6">
                  {/* Minimal Clock & Container Label */}
                  <div className="px-1">
                    <div
                      className={`font-display text-4xl font-semibold tracking-tight tabular-nums ${
                        isLightWallpaper ? 'text-slate-900' : 'text-white drop-shadow-xs'
                      }`}
                    >
                      {formatShortClock()}
                    </div>
                    <div
                      className={`mt-1 text-xs font-medium ${
                        isLightWallpaper ? 'text-slate-700' : 'text-white/85'
                      }`}
                    >
                      {space.name} · {space.installedApps.length} installed apps
                    </div>
                  </div>

                  {/* Pre-installed Play Store Spotlight Banner on Home */}
                  <button
                    type="button"
                    onClick={() => onOpenApp('playstore')}
                    className={`flex w-full items-center justify-between gap-3 rounded-2xl px-3.5 py-2.5 text-left transition-transform active:scale-[0.98] cursor-pointer ${
                      isLightWallpaper
                        ? 'bg-white/85 text-slate-900 shadow-sm backdrop-blur-md'
                        : 'bg-black/45 text-white backdrop-blur-md ring-1 ring-white/15'
                    }`}
                  >
                    <div className="flex items-center gap-2.5 min-w-0">
                      <AppIcon glyph="playstore" size="sm" />
                      <div className="min-w-0">
                        <div className="text-xs font-semibold truncate">
                          Open Play Store
                        </div>
                        <div
                          className={`text-[10px] truncate ${
                            isLightWallpaper ? 'text-slate-600' : 'text-white/75'
                          }`}
                        >
                          {activeJobsCount > 0
                            ? `Installing ${activeJobsCount} app${activeJobsCount > 1 ? 's' : ''}...`
                            : 'Pre-installed · Tap to install apps'}
                        </div>
                      </div>
                    </div>
                    <Plus size={16} className="shrink-0 opacity-80" />
                  </button>

                  {/* App Grid */}
                  <div className="grid grid-cols-4 gap-x-2 gap-y-5 px-0.5">
                    {/* Pre-installed Play Store */}
                    <HomeAppTile
                      label="Play Store"
                      glyph="playstore"
                      isLight={isLightWallpaper}
                      onClick={() => onOpenApp('playstore')}
                    />
                    <HomeAppTile
                      label="Files"
                      glyph="files"
                      bg="#0F766E"
                      isLight={isLightWallpaper}
                      onClick={() => onOpenApp('files')}
                    />
                    <HomeAppTile
                      label="Browser"
                      glyph="browser"
                      bg="#0369A1"
                      isLight={isLightWallpaper}
                      onClick={() => onOpenApp('browser')}
                    />
                    <HomeAppTile
                      label="Settings"
                      glyph="settings"
                      bg="#334155"
                      isLight={isLightWallpaper}
                      onClick={() => onOpenApp('settings')}
                    />

                    {/* User-installed apps inside this space */}
                    {space.installedApps.map((app) => (
                      <HomeAppTile
                        key={app.appId}
                        label={app.name.split(' ')[0]}
                        glyph={app.glyph}
                        bg={app.iconBg}
                        isLight={isLightWallpaper}
                        onClick={() => onOpenApp(app.appId)}
                      />
                    ))}

                    {/* Quick Get Apps Shortcut */}
                    <button
                      type="button"
                      onClick={() => onOpenApp('playstore')}
                      className="flex flex-col items-center gap-1.5 group cursor-pointer focus-visible:outline-none"
                    >
                      <div
                        className={`flex h-11 w-11 items-center justify-center rounded-xl border border-dashed transition-transform group-active:scale-95 ${
                          isLightWallpaper
                            ? 'border-slate-500/70 bg-white/60 text-slate-800'
                            : 'border-white/40 bg-black/25 text-white'
                        }`}
                      >
                        <Plus size={18} />
                      </div>
                      <span
                        className={`text-[10px] font-medium truncate w-full text-center ${
                          isLightWallpaper ? 'text-slate-800' : 'text-white drop-shadow-xs'
                        }`}
                      >
                        Add app
                      </span>
                    </button>
                  </div>
                </div>

                {/* Bottom Dock */}
                <div
                  className={`flex items-center justify-around rounded-2xl px-3 py-2.5 backdrop-blur-md ${
                    isLightWallpaper
                      ? 'bg-white/75 ring-1 ring-slate-900/5'
                      : 'bg-black/40 ring-1 ring-white/10'
                  }`}
                >
                  <button
                    type="button"
                    onClick={() => onOpenApp('playstore')}
                    aria-label="Open Play Store"
                    className="transition-transform active:scale-90 cursor-pointer"
                  >
                    <AppIcon glyph="playstore" size="md" />
                  </button>
                  <button
                    type="button"
                    onClick={() => onOpenApp('browser')}
                    aria-label="Open Browser"
                    className="transition-transform active:scale-90 cursor-pointer"
                  >
                    <AppIcon glyph="browser" bg="#0369A1" size="md" />
                  </button>
                  <button
                    type="button"
                    onClick={() => onOpenApp('files')}
                    aria-label="Open Files"
                    className="transition-transform active:scale-90 cursor-pointer"
                  >
                    <AppIcon glyph="files" bg="#0F766E" size="md" />
                  </button>
                  <button
                    type="button"
                    onClick={() => onOpenApp('settings')}
                    aria-label="Open Settings"
                    className="transition-transform active:scale-90 cursor-pointer"
                  >
                    <AppIcon glyph="settings" bg="#334155" size="md" />
                  </button>
                </div>
              </div>
            )}
          </div>

          {/* Android 3-Button Navigation Bar */}
          <div className="relative z-20 flex h-11 items-center justify-around bg-[#111318] text-slate-300 shrink-0">
            <button
              type="button"
              onClick={() => {
                if (recentAppsOpen) {
                  setRecentAppsOpen(false);
                } else {
                  onOpenApp(null);
                }
              }}
              aria-label="Back"
              className="flex h-full flex-1 items-center justify-center hover:text-white cursor-pointer"
            >
              <ChevronLeft size={18} />
            </button>
            <button
              type="button"
              onClick={() => {
                setRecentAppsOpen(false);
                onOpenApp(null);
              }}
              aria-label="Home"
              className="flex h-full flex-1 items-center justify-center hover:text-white cursor-pointer"
            >
              <Circle size={13} strokeWidth={2.2} />
            </button>
            <button
              type="button"
              onClick={() => setRecentAppsOpen((v) => !v)}
              aria-label="Recent apps"
              className="flex h-full flex-1 items-center justify-center hover:text-white cursor-pointer"
            >
              <Square size={12} strokeWidth={2.2} />
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}

function HomeAppTile({
  label,
  glyph,
  bg,
  isLight,
  onClick,
}: {
  label: string;
  glyph: CatalogApp['glyph'] | 'playstore' | 'files' | 'browser' | 'settings';
  bg?: string;
  isLight: boolean;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="flex flex-col items-center gap-1.5 group cursor-pointer focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#057A55]"
    >
      <div className="transition-transform duration-150 group-hover:-translate-y-0.5 group-active:scale-95">
        <AppIcon glyph={glyph} bg={bg} size="md" />
      </div>
      <span
        className={`w-full truncate text-center text-[10px] font-medium ${
          isLight ? 'text-slate-900' : 'text-white drop-shadow-xs'
        }`}
      >
        {label}
      </span>
    </button>
  );
}
