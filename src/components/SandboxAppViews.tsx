import { useState } from 'react';
import {
  ArrowLeft,
  ArrowRight,
  Download,
  FileText,
  Folder,
  Globe,
  Image as ImageIcon,
  Lock,
  Package,
  PackagePlus,
  Pause,
  Play,
  Plus,
  RotateCcw,
  Send,
  Shield,
  Trash2,
} from 'lucide-react';
import { DEVICE_PRESETS, VIRTUAL_REGIONS, WALLPAPER_OPTIONS } from '../data/catalog';
import { InstalledAppRecord, VirtualFileItem, VirtualSpace } from '../types';
import { exportSpaceToJson, formatStorage, getSpaceStorageMB } from '../utils/storage';
import { AppIcon } from './AppIcon';

/* ── Isolated Virtual Files App ── */
export function VirtualFilesApp({
  space,
  onOpenSideload,
  onDeleteFile,
  onQuickInstallApk,
}: {
  space: VirtualSpace;
  onOpenSideload: () => void;
  onDeleteFile: (fileId: string) => void;
  onQuickInstallApk: (file: VirtualFileItem) => void;
}) {
  const [folder, setFolder] = useState<'ALL' | VirtualFileItem['path']>('ALL');
  const folders: { id: 'ALL' | VirtualFileItem['path']; label: string }[] = [
    { id: 'ALL', label: 'All' },
    { id: '/Download', label: 'Download' },
    { id: '/DCIM', label: 'DCIM' },
    { id: '/Documents', label: 'Documents' },
    { id: '/Android/obb', label: 'OBB' },
  ];

  const items =
    folder === 'ALL'
      ? space.files
      : space.files.filter((f) => f.path === folder);

  const storage = getSpaceStorageMB(space);

  return (
    <div className="flex h-full flex-col bg-white dark:bg-[#161B22]">
      <div className="border-b border-slate-200 px-3.5 py-3 dark:border-slate-800 shrink-0">
        <div className="flex items-center justify-between gap-2">
          <div>
            <h3 className="font-display text-sm font-bold text-slate-900 dark:text-slate-100">
              Files
            </h3>
            <p className="font-mono text-[10px] text-slate-500 dark:text-slate-400">
              /virtual/{space.id} · {formatStorage(storage.filesMB)}
            </p>
          </div>
          <button
            type="button"
            onClick={onOpenSideload}
            className="inline-flex items-center gap-1 rounded-lg bg-[#057A55] px-2.5 py-1.5 text-[11px] font-medium text-white hover:bg-[#046C4E] cursor-pointer"
          >
            <PackagePlus size={13} />
            <span>Add APK</span>
          </button>
        </div>
        <div className="mt-2.5 flex items-center gap-1 overflow-x-auto clean-scroll">
          {folders.map((f) => (
            <button
              key={f.id}
              type="button"
              onClick={() => setFolder(f.id)}
              className={`rounded-md px-2.5 py-1 text-[11px] font-medium whitespace-nowrap cursor-pointer ${
                folder === f.id
                  ? 'bg-slate-900 text-white dark:bg-slate-100 dark:text-slate-900'
                  : 'bg-slate-100 text-slate-600 dark:bg-slate-800 dark:text-slate-300'
              }`}
            >
              {f.label}
            </button>
          ))}
        </div>
      </div>

      <div className="flex-1 overflow-y-auto clean-scroll divide-y divide-slate-100 px-3.5 dark:divide-slate-800">
        {items.length === 0 ? (
          <div className="py-12 text-center text-xs text-slate-500 dark:text-slate-400">
            No files in this isolated folder.
          </div>
        ) : (
          items.map((f) => (
            <div key={f.id} className="flex items-center justify-between gap-2 py-2.5">
              <div className="flex min-w-0 flex-1 items-center gap-2.5">
                <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-slate-100 text-slate-600 dark:bg-slate-800 dark:text-slate-300 shrink-0">
                  {f.type === 'apk' ? (
                    <Package size={15} className="text-[#057A55] dark:text-emerald-400" />
                  ) : f.type === 'image' ? (
                    <ImageIcon size={15} />
                  ) : f.type === 'doc' ? (
                    <FileText size={15} />
                  ) : (
                    <Folder size={15} />
                  )}
                </div>
                <div className="min-w-0">
                  <div className="truncate text-xs font-medium text-slate-900 dark:text-slate-100">
                    {f.name}
                  </div>
                  <div className="text-[10px] text-slate-500 dark:text-slate-400 tabular-nums">
                    {f.path} · {f.sizeMB.toFixed(1)} MB · {f.modifiedAt}
                  </div>
                </div>
              </div>
              <div className="flex items-center gap-1 shrink-0">
                {f.type === 'apk' && (
                  <button
                    type="button"
                    onClick={() => onQuickInstallApk(f)}
                    className="rounded-md bg-[#057A55] px-2 py-1 text-[10px] font-medium text-white hover:bg-[#046C4E] cursor-pointer"
                  >
                    Install
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => onDeleteFile(f.id)}
                  aria-label={`Delete ${f.name}`}
                  className="p-1.5 text-slate-400 hover:text-red-500 cursor-pointer"
                >
                  <Trash2 size={13} />
                </button>
              </div>
            </div>
          ))
        )}
      </div>
    </div>
  );
}

/* ── Isolated Sandbox Browser ── */
export function VirtualBrowserApp({
  space,
  onVisitUrl,
  onClearHistory,
}: {
  space: VirtualSpace;
  onVisitUrl: (title: string, url: string) => void;
  onClearHistory: () => void;
}) {
  const [urlInput, setUrlInput] = useState('https://play.google.com/store');
  const [currentUrl, setCurrentUrl] = useState<string | null>(null);

  const bookmarks = [
    { title: 'Google Play Web', url: 'https://play.google.com/store' },
    { title: 'Account Security', url: 'https://myaccount.google.com/security' },
    { title: 'Sandbox Check', url: 'https://browserleaks.com/ip' },
  ];

  const handleGo = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = urlInput.trim();
    if (!trimmed) return;
    const normalized = trimmed.startsWith('http') ? trimmed : `https://${trimmed}`;
    setCurrentUrl(normalized);
    onVisitUrl(normalized.replace(/^https?:\/\//, '').split('/')[0], normalized);
  };

  return (
    <div className="flex h-full flex-col bg-white dark:bg-[#161B22]">
      <form
        onSubmit={handleGo}
        className="flex items-center gap-1.5 border-b border-slate-200 px-2.5 py-2 dark:border-slate-800 shrink-0"
      >
        <div className="flex min-w-0 flex-1 items-center gap-1.5 rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1.5 dark:border-slate-700 dark:bg-slate-900">
          <Lock size={12} className="text-[#057A55] dark:text-emerald-400 shrink-0" />
          <input
            type="text"
            value={urlInput}
            onChange={(e) => setUrlInput(e.target.value)}
            className="w-full min-w-0 bg-transparent text-xs text-slate-900 focus:outline-none dark:text-slate-100"
            aria-label="Sandbox browser address"
          />
        </div>
        <button
          type="submit"
          aria-label="Navigate"
          className="inline-flex h-8 w-8 items-center justify-center rounded-lg bg-[#057A55] text-white hover:bg-[#046C4E] cursor-pointer shrink-0"
        >
          <ArrowRight size={14} />
        </button>
      </form>

      <div className="flex-1 overflow-y-auto clean-scroll p-3.5 space-y-4">
        {currentUrl ? (
          <div className="space-y-3">
            <button
              type="button"
              onClick={() => setCurrentUrl(null)}
              className="inline-flex items-center gap-1 text-xs font-medium text-slate-600 hover:text-slate-900 dark:text-slate-300 cursor-pointer"
            >
              <ArrowLeft size={13} />
              <span>Bookmarks</span>
            </button>
            <div className="rounded-xl border border-slate-200 bg-slate-50 p-4 dark:border-slate-700 dark:bg-slate-900">
              <div className="flex items-center gap-2 text-xs font-semibold text-slate-900 dark:text-slate-100">
                <Globe size={14} className="text-[#057A55]" />
                <span className="truncate">{currentUrl}</span>
              </div>
              <p className="mt-2 text-xs leading-relaxed text-slate-600 dark:text-slate-300">
                This session uses an isolated cookie jar bound to <strong>{space.name}</strong> ({space.isolation.virtualRegion}). Cookies, logins, and downloads never cross into other spaces or your host browser.
              </p>
              <div className="mt-3 text-[11px] text-slate-500 dark:text-slate-400">
                Profile: {space.isolation.deviceModel} · {space.isolation.androidVersion}
              </div>
            </div>
          </div>
        ) : (
          <>
            <div>
              <div className="text-xs font-semibold text-slate-900 dark:text-slate-100 mb-2">
                Isolated bookmarks
              </div>
              <div className="divide-y divide-slate-100 dark:divide-slate-800">
                {bookmarks.map((b) => (
                  <button
                    key={b.url}
                    type="button"
                    onClick={() => {
                      setUrlInput(b.url);
                      setCurrentUrl(b.url);
                      onVisitUrl(b.title, b.url);
                    }}
                    className="flex w-full items-center justify-between py-2.5 text-left hover:opacity-80 cursor-pointer"
                  >
                    <div className="min-w-0">
                      <div className="text-xs font-medium text-slate-900 dark:text-slate-100 truncate">
                        {b.title}
                      </div>
                      <div className="text-[11px] text-slate-500 dark:text-slate-400 truncate">
                        {b.url}
                      </div>
                    </div>
                    <ArrowRight size={13} className="text-slate-400 shrink-0" />
                  </button>
                ))}
              </div>
            </div>

            <div>
              <div className="flex items-center justify-between mb-2">
                <span className="text-xs font-semibold text-slate-900 dark:text-slate-100">
                  Space history
                </span>
                {space.browserHistory.length > 0 && (
                  <button
                    type="button"
                    onClick={onClearHistory}
                    className="text-[11px] text-red-600 hover:underline dark:text-red-400 cursor-pointer"
                  >
                    Clear
                  </button>
                )}
              </div>
              {space.browserHistory.length === 0 ? (
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  History is empty inside this space.
                </p>
              ) : (
                <div className="divide-y divide-slate-100 dark:divide-slate-800">
                  {space.browserHistory.map((h) => (
                    <div key={h.id} className="py-2">
                      <div className="text-xs font-medium text-slate-800 dark:text-slate-200 truncate">
                        {h.title}
                      </div>
                      <div className="text-[10px] text-slate-500 dark:text-slate-400 truncate">
                        {h.url} · {h.visitedAt}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </>
        )}
      </div>
    </div>
  );
}

/* ── Virtual Container Settings App ── */
export function VirtualSettingsApp({
  space,
  onUpdateSpace,
  onClearAllCache,
  onResetSpace,
}: {
  space: VirtualSpace;
  onUpdateSpace: (updater: (s: VirtualSpace) => VirtualSpace) => void;
  onClearAllCache: () => void;
  onResetSpace: () => void;
}) {
  return (
    <div className="flex h-full flex-col bg-white dark:bg-[#161B22]">
      <div className="border-b border-slate-200 px-3.5 py-3 dark:border-slate-800 shrink-0">
        <h3 className="font-display text-sm font-bold text-slate-900 dark:text-slate-100">
          Space Settings
        </h3>
        <p className="text-[11px] text-slate-500 dark:text-slate-400">
          Standalone container · Not a Work Profile
        </p>
      </div>

      <div className="flex-1 overflow-y-auto clean-scroll p-3.5 space-y-4">
        {/* Wallpaper picker */}
        <div className="space-y-2">
          <label className="text-xs font-semibold text-slate-800 dark:text-slate-100">
            Wallpaper
          </label>
          <div className="grid grid-cols-3 gap-2">
            {WALLPAPER_OPTIONS.map((wp) => {
              const selected = space.wallpaperId === wp.id;
              return (
                <button
                  key={wp.id}
                  type="button"
                  onClick={() =>
                    onUpdateSpace((s) => ({
                      ...s,
                      wallpaperId: wp.id,
                      wallpaperUrl: wp.url,
                    }))
                  }
                  className={`overflow-hidden rounded-lg border text-left cursor-pointer ${
                    selected
                      ? 'border-[#057A55] ring-2 ring-[#057A55]/25'
                      : 'border-slate-200 dark:border-slate-700'
                  }`}
                >
                  <img
                    src={wp.url}
                    alt={wp.label}
                    referrerPolicy="no-referrer"
                    className="h-12 w-full object-cover"
                  />
                  <div className="truncate px-1.5 py-1 text-[10px] font-medium text-slate-700 dark:text-slate-300">
                    {wp.label}
                  </div>
                </button>
              );
            })}
          </div>
        </div>

        {/* Device profile */}
        <div className="space-y-1.5">
          <label className="text-xs font-semibold text-slate-800 dark:text-slate-100">
            Virtual device identity
          </label>
          <select
            value={space.isolation.deviceModel}
            onChange={(e) => {
              const preset = DEVICE_PRESETS.find((d) => d.model === e.target.value);
              if (!preset) return;
              onUpdateSpace((s) => ({
                ...s,
                isolation: {
                  ...s.isolation,
                  deviceModel: preset.model,
                  androidVersion: preset.androidVersion,
                },
              }));
            }}
            className="w-full rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-xs text-slate-900 focus:border-[#057A55] focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
          >
            {DEVICE_PRESETS.map((p) => (
              <option key={p.model} value={p.model}>
                {p.model} ({p.androidVersion})
              </option>
            ))}
          </select>
        </div>

        {/* Virtual region */}
        <div className="space-y-1.5">
          <label className="text-xs font-semibold text-slate-800 dark:text-slate-100">
            Play Store region
          </label>
          <select
            value={space.isolation.virtualRegion}
            onChange={(e) =>
              onUpdateSpace((s) => ({
                ...s,
                isolation: { ...s.isolation, virtualRegion: e.target.value },
              }))
            }
            className="w-full rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-xs text-slate-900 focus:border-[#057A55] focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
          >
            {VIRTUAL_REGIONS.map((r) => (
              <option key={r} value={r}>
                {r}
              </option>
            ))}
          </select>
        </div>

        {/* Actions */}
        <div className="space-y-2 border-t border-slate-200 pt-3 dark:border-slate-800">
          <button
            type="button"
            onClick={() => exportSpaceToJson(space)}
            className="flex w-full items-center justify-center gap-1.5 rounded-lg border border-slate-300 px-3 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-slate-800 cursor-pointer"
          >
            <Download size={13} />
            <span>Export container backup</span>
          </button>
          <button
            type="button"
            onClick={onClearAllCache}
            className="flex w-full items-center justify-center gap-1.5 rounded-lg border border-slate-300 px-3 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-slate-800 cursor-pointer"
          >
            <RotateCcw size={13} />
            <span>Clear all app cache</span>
          </button>
          <button
            type="button"
            onClick={onResetSpace}
            className="flex w-full items-center justify-center gap-1.5 rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-xs font-medium text-red-700 hover:bg-red-100 dark:border-red-900/60 dark:bg-red-950/40 dark:text-red-300 cursor-pointer"
          >
            <Trash2 size={13} />
            <span>Wipe installed apps in space</span>
          </button>
        </div>
      </div>
    </div>
  );
}

/* ── Installed User App Runtime View inside the Virtual Space ── */
export function SandboxInstalledAppView({
  space,
  app,
  onSendMessage,
  onAddNote,
  onRemoveNote,
  onClearAppCache,
  onUninstall,
}: {
  space: VirtualSpace;
  app: InstalledAppRecord;
  onSendMessage: (text: string) => void;
  onAddNote: (text: string) => void;
  onRemoveNote: (index: number) => void;
  onClearAppCache: () => void;
  onUninstall: () => void;
}) {
  const [input, setInput] = useState('');
  const [isPlaying, setIsPlaying] = useState(false);

  const isMessaging = app.category === 'Messaging';
  const isProductivity = app.category === 'Productivity';
  const isMedia = app.category === 'Media';

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const cleaned = input.trim();
    if (!cleaned) return;
    if (isMessaging) onSendMessage(cleaned);
    if (isProductivity) onAddNote(cleaned);
    setInput('');
  };

  return (
    <div className="flex h-full flex-col bg-white dark:bg-[#161B22]">
      {/* App Header */}
      <div
        style={{ backgroundColor: app.iconBg }}
        className="flex items-center justify-between gap-2 px-3.5 py-3 text-white shrink-0"
      >
        <div className="flex min-w-0 items-center gap-2.5">
          <AppIcon glyph={app.glyph} bg="rgba(255,255,255,0.18)" size="xs" />
          <div className="min-w-0">
            <div className="truncate text-sm font-semibold leading-tight">
              {app.name}
            </div>
            <div className="truncate text-[10px] text-white/80">
              Isolated inside {space.name}
            </div>
          </div>
        </div>
        <Shield size={15} className="text-white/80 shrink-0" />
      </div>

      {/* Category-tailored interactive sandbox view */}
      {isMessaging ? (
        <div className="flex flex-1 flex-col min-h-0">
          <div className="flex-1 overflow-y-auto clean-scroll p-3 space-y-2.5 bg-slate-50 dark:bg-[#0D1117]">
            {(app.sandboxMessages || []).length === 0 ? (
              <div className="rounded-xl bg-white p-3 text-center text-xs text-slate-500 border border-slate-200 dark:bg-[#161B22] dark:border-slate-800 dark:text-slate-400">
                Separate {app.name} inbox inside {space.name}. Send a test message to keep inside this space.
              </div>
            ) : (
              (app.sandboxMessages || []).map((m) => (
                <div
                  key={m.id}
                  className={`flex ${m.sender === 'me' ? 'justify-end' : 'justify-start'}`}
                >
                  <div
                    className={`max-w-[82%] rounded-2xl px-3 py-2 text-xs ${
                      m.sender === 'me'
                        ? 'bg-[#057A55] text-white'
                        : 'border border-slate-200 bg-white text-slate-800 dark:border-slate-700 dark:bg-[#161B22] dark:text-slate-100'
                    }`}
                  >
                    <p>{m.text}</p>
                    <div
                      className={`mt-1 text-[9px] tabular-nums ${
                        m.sender === 'me' ? 'text-emerald-100' : 'text-slate-400'
                      }`}
                    >
                      {m.time}
                    </div>
                  </div>
                </div>
              ))
            )}
          </div>
          <form
            onSubmit={handleSubmit}
            className="flex items-center gap-2 border-t border-slate-200 bg-white p-2.5 dark:border-slate-800 dark:bg-[#161B22] shrink-0"
          >
            <input
              type="text"
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder={`Message in ${space.name}...`}
              className="min-w-0 flex-1 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-xs text-slate-900 focus:border-[#057A55] focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
            />
            <button
              type="submit"
              aria-label="Send message"
              className="inline-flex h-8 w-8 items-center justify-center rounded-lg bg-[#057A55] text-white hover:bg-[#046C4E] cursor-pointer shrink-0"
            >
              <Send size={13} />
            </button>
          </form>
        </div>
      ) : isProductivity ? (
        <div className="flex flex-1 flex-col min-h-0">
          <div className="flex-1 overflow-y-auto clean-scroll p-3.5 space-y-2">
            {(app.sandboxNotes || []).length === 0 ? (
              <p className="py-8 text-center text-xs text-slate-500 dark:text-slate-400">
                Add private notes saved exclusively inside {space.name}.
              </p>
            ) : (
              (app.sandboxNotes || []).map((note, idx) => (
                <div
                  key={`${idx}-${note.slice(0, 8)}`}
                  className="flex items-start justify-between gap-2 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-xs text-slate-800 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
                >
                  <span className="leading-relaxed">{note}</span>
                  <button
                    type="button"
                    onClick={() => onRemoveNote(idx)}
                    aria-label="Delete note"
                    className="text-slate-400 hover:text-red-500 shrink-0 cursor-pointer"
                  >
                    <Trash2 size={12} />
                  </button>
                </div>
              ))
            )}
          </div>
          <form
            onSubmit={handleSubmit}
            className="flex items-center gap-2 border-t border-slate-200 p-2.5 dark:border-slate-800 shrink-0"
          >
            <input
              type="text"
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder="New isolated note..."
              className="min-w-0 flex-1 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-xs text-slate-900 focus:border-[#057A55] focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
            />
            <button
              type="submit"
              aria-label="Add note"
              className="inline-flex h-8 w-8 items-center justify-center rounded-lg bg-[#057A55] text-white hover:bg-[#046C4E] cursor-pointer shrink-0"
            >
              <Plus size={14} />
            </button>
          </form>
        </div>
      ) : isMedia ? (
        <div className="flex flex-1 flex-col items-center justify-between p-5 text-center">
          <div className="space-y-3 pt-4">
            <AppIcon glyph={app.glyph} bg={app.iconBg} size="xl" className="mx-auto" />
            <div>
              <h4 className="font-display text-sm font-bold text-slate-900 dark:text-slate-100">
                {app.name} Sandbox Session
              </h4>
              <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
                Offline media cache isolated in /virtual/{space.id}
              </p>
            </div>
            <button
              type="button"
              onClick={() => setIsPlaying((p) => !p)}
              className="mx-auto inline-flex items-center gap-2 rounded-lg bg-[#057A55] px-5 py-2 text-xs font-semibold text-white hover:bg-[#046C4E] cursor-pointer"
            >
              {isPlaying ? <Pause size={14} /> : <Play size={14} />}
              <span>{isPlaying ? 'Pause preview' : 'Play preview'}</span>
            </button>
          </div>
          <AppQuickFooter app={app} onClearAppCache={onClearAppCache} onUninstall={onUninstall} />
        </div>
      ) : (
        <div className="flex flex-1 flex-col justify-between p-4">
          <div className="space-y-3 text-center pt-5">
            <AppIcon glyph={app.glyph} bg={app.iconBg} size="xl" className="mx-auto" />
            <div>
              <h4 className="font-display text-base font-bold text-slate-900 dark:text-slate-100">
                {app.name}
              </h4>
              <p className="mt-0.5 font-mono text-[10px] text-slate-500 dark:text-slate-400">
                {app.packageId}
              </p>
            </div>
            <p className="text-xs leading-relaxed text-slate-600 dark:text-slate-300">
              Running with isolated data, cookies, and Google Play sign-in inside{' '}
              <strong>{space.name}</strong>.
            </p>
            <div className="grid grid-cols-3 divide-x divide-slate-200 rounded-xl border border-slate-200 py-2.5 text-center dark:divide-slate-800 dark:border-slate-800">
              <div>
                <div className="text-xs font-semibold text-slate-900 dark:text-slate-100 tabular-nums">
                  {app.sizeMB} MB
                </div>
                <div className="text-[10px] text-slate-500">App</div>
              </div>
              <div>
                <div className="text-xs font-semibold text-slate-900 dark:text-slate-100 tabular-nums">
                  {app.dataMB} MB
                </div>
                <div className="text-[10px] text-slate-500">Data</div>
              </div>
              <div>
                <div className="text-xs font-semibold text-slate-900 dark:text-slate-100 tabular-nums">
                  {app.cacheMB} MB
                </div>
                <div className="text-[10px] text-slate-500">Cache</div>
              </div>
            </div>
          </div>

          <AppQuickFooter app={app} onClearAppCache={onClearAppCache} onUninstall={onUninstall} />
        </div>
      )}
    </div>
  );
}

function AppQuickFooter({
  app,
  onClearAppCache,
  onUninstall,
}: {
  app: InstalledAppRecord;
  onClearAppCache: () => void;
  onUninstall: () => void;
}) {
  return (
    <div className="w-full space-y-2 border-t border-slate-200 pt-3 dark:border-slate-800">
      <div className="flex items-center justify-between text-[11px] text-slate-500 dark:text-slate-400 tabular-nums">
        <span>Version {app.version}</span>
        <span>{app.source === 'sideload' ? 'Sideloaded APK' : 'Play Store'}</span>
      </div>
      <div className="flex items-center gap-2">
        <button
          type="button"
          onClick={onClearAppCache}
          className="flex-1 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-slate-800 cursor-pointer"
        >
          Clear cache
        </button>
        <button
          type="button"
          onClick={onUninstall}
          className="flex-1 rounded-lg border border-red-200 bg-red-50 px-3 py-1.5 text-xs font-medium text-red-700 hover:bg-red-100 dark:border-red-900/60 dark:bg-red-950/40 dark:text-red-300 cursor-pointer"
        >
          Uninstall
        </button>
      </div>
    </div>
  );
}
