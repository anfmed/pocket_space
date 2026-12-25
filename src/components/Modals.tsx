import { useState } from 'react';
import { PackagePlus, X } from 'lucide-react';
import { WALLPAPER_OPTIONS } from '../data/catalog';
import { AppCategory } from '../types';

interface CreateSpaceModalProps {
  open: boolean;
  onClose: () => void;
  onCreate: (payload: {
    name: string;
    purpose: string;
    googleAccount: string | null;
    wallpaperId: string;
    storageQuotaGB: number;
  }) => void;
}

export function CreateSpaceModal({ open, onClose, onCreate }: CreateSpaceModalProps) {
  const [name, setName] = useState('');
  const [purpose, setPurpose] = useState('Separate apps & Play Store account');
  const [googleAccount, setGoogleAccount] = useState('');
  const [wallpaperId, setWallpaperId] = useState(WALLPAPER_OPTIONS[0].id);
  const [storageQuotaGB, setStorageQuotaGB] = useState(16);

  if (!open) return null;

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const cleaned = name.trim();
    if (!cleaned) return;
    onCreate({
      name: cleaned,
      purpose: purpose.trim() || 'Standalone virtual container',
      googleAccount: googleAccount.trim() || null,
      wallpaperId,
      storageQuotaGB,
    });
    setName('');
    setGoogleAccount('');
    onClose();
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 backdrop-blur-xs"
      role="dialog"
      aria-modal="true"
      aria-label="Create new virtual space"
    >
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-2xl dark:border-slate-800 dark:bg-[#161B22]">
        <div className="flex items-start justify-between gap-3">
          <div>
            <h2 className="font-display text-lg font-bold text-slate-900 dark:text-slate-100">
              Create virtual space
            </h2>
            <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
              Play Store, Files, Browser &amp; Settings are pre-installed automatically.
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close modal"
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-700 dark:hover:bg-slate-800 cursor-pointer"
          >
            <X size={18} />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="mt-5 space-y-4">
          <div className="space-y-1.5">
            <label className="text-xs font-medium text-slate-700 dark:text-slate-300">
              Space name
            </label>
            <input
              type="text"
              required
              autoFocus
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="e.g. Media Vault, Second Social, Dev Box"
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-[#057A55] focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
            />
          </div>

          <div className="space-y-1.5">
            <label className="text-xs font-medium text-slate-700 dark:text-slate-300">
              Purpose
            </label>
            <input
              type="text"
              value={purpose}
              onChange={(e) => setPurpose(e.target.value)}
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-[#057A55] focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
            />
          </div>

          <div className="space-y-1.5">
            <label className="text-xs font-medium text-slate-700 dark:text-slate-300">
              Separate Play Store Google account (optional)
            </label>
            <input
              type="email"
              value={googleAccount}
              onChange={(e) => setGoogleAccount(e.target.value)}
              placeholder="space.account@gmail.com"
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-[#057A55] focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
            />
          </div>

          <div className="space-y-1.5">
            <label className="text-xs font-medium text-slate-700 dark:text-slate-300">
              Storage quota
            </label>
            <div className="grid grid-cols-3 gap-2">
              {[8, 16, 32].map((gb) => (
                <button
                  key={gb}
                  type="button"
                  onClick={() => setStorageQuotaGB(gb)}
                  className={`rounded-lg border py-2 text-xs font-semibold tabular-nums cursor-pointer ${
                    storageQuotaGB === gb
                      ? 'border-[#057A55] bg-[#ECFDF5] text-[#046C4E] dark:border-emerald-500 dark:bg-emerald-950/40 dark:text-emerald-300'
                      : 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-300'
                  }`}
                >
                  {gb} GB
                </button>
              ))}
            </div>
          </div>

          <div className="space-y-1.5">
            <label className="text-xs font-medium text-slate-700 dark:text-slate-300">
              Wallpaper
            </label>
            <div className="grid grid-cols-3 gap-2">
              {WALLPAPER_OPTIONS.map((wp) => (
                <button
                  key={wp.id}
                  type="button"
                  onClick={() => setWallpaperId(wp.id)}
                  className={`overflow-hidden rounded-lg border text-left cursor-pointer ${
                    wallpaperId === wp.id
                      ? 'border-[#057A55] ring-2 ring-[#057A55]/25'
                      : 'border-slate-200 dark:border-slate-700'
                  }`}
                >
                  <img
                    src={wp.url}
                    alt={wp.label}
                    referrerPolicy="no-referrer"
                    className="h-14 w-full object-cover"
                  />
                  <div className="truncate px-2 py-1 text-[10px] font-medium text-slate-700 dark:text-slate-300">
                    {wp.label}
                  </div>
                </button>
              ))}
            </div>
          </div>

          <div className="flex items-center justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={onClose}
              className="rounded-lg border border-slate-300 px-4 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-300 dark:hover:bg-slate-800 cursor-pointer"
            >
              Cancel
            </button>
            <button
              type="submit"
              className="rounded-lg bg-[#057A55] px-4 py-2 text-xs font-semibold text-white hover:bg-[#046C4E] cursor-pointer"
            >
              Create space
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}

interface SideloadModalProps {
  open: boolean;
  spaceName: string;
  onClose: () => void;
  onInstallApk: (payload: {
    name: string;
    packageId: string;
    version: string;
    sizeMB: number;
    category: AppCategory;
    accentColor: string;
  }) => void;
}

const COLOR_SWATCHES = ['#057A55', '#0369A1', '#4338CA', '#B45309', '#BE123C', '#334155'];

export function SideloadApkModal({
  open,
  spaceName,
  onClose,
  onInstallApk,
}: SideloadModalProps) {
  const [name, setName] = useState('');
  const [packageId, setPackageId] = useState('com.custom.app');
  const [version, setVersion] = useState('1.0.0');
  const [sizeMB, setSizeMB] = useState(32);
  const [category, setCategory] = useState<AppCategory>('Utilities');
  const [accentColor, setAccentColor] = useState(COLOR_SWATCHES[0]);

  if (!open) return null;

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim()) return;
    onInstallApk({
      name: name.trim(),
      packageId: packageId.trim() || `com.sideload.${name.toLowerCase().replace(/\W+/g, '')}`,
      version: version.trim() || '1.0.0',
      sizeMB: Math.max(4, Number(sizeMB) || 24),
      category,
      accentColor,
    });
    setName('');
    onClose();
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 backdrop-blur-xs"
      role="dialog"
      aria-modal="true"
      aria-label="Sideload APK package"
    >
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-2xl dark:border-slate-800 dark:bg-[#161B22]">
        <div className="flex items-start justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-[#ECFDF5] text-[#057A55] dark:bg-emerald-950/50 dark:text-emerald-400">
              <PackagePlus size={18} />
            </div>
            <div>
              <h2 className="font-display text-base font-bold text-slate-900 dark:text-slate-100">
                Sideload APK
              </h2>
              <p className="text-xs text-slate-500 dark:text-slate-400">
                Install a custom package directly into {spaceName}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close modal"
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
          >
            <X size={18} />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="mt-5 space-y-3.5">
          <div className="space-y-1">
            <label className="text-xs font-medium text-slate-700 dark:text-slate-300">
              App name
            </label>
            <input
              type="text"
              required
              autoFocus
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="e.g. F-Droid, Aurora Store, My Beta App"
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-[#057A55] focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
            />
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div className="space-y-1">
              <label className="text-xs font-medium text-slate-700 dark:text-slate-300">
                Package ID
              </label>
              <input
                type="text"
                value={packageId}
                onChange={(e) => setPackageId(e.target.value)}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 font-mono text-xs text-slate-900 focus:border-[#057A55] focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
              />
            </div>
            <div className="space-y-1">
              <label className="text-xs font-medium text-slate-700 dark:text-slate-300">
                Category
              </label>
              <select
                value={category}
                onChange={(e) => setCategory(e.target.value as AppCategory)}
                className="w-full rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-xs text-slate-900 focus:border-[#057A55] focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
              >
                {(['Utilities', 'Messaging', 'Productivity', 'Media', 'Games', 'Social', 'Finance'] as AppCategory[]).map(
                  (c) => (
                    <option key={c} value={c}>
                      {c}
                    </option>
                  )
                )}
              </select>
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div className="space-y-1">
              <label className="text-xs font-medium text-slate-700 dark:text-slate-300">
                Version
              </label>
              <input
                type="text"
                value={version}
                onChange={(e) => setVersion(e.target.value)}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 font-mono text-xs text-slate-900 focus:border-[#057A55] focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
              />
            </div>
            <div className="space-y-1">
              <label className="text-xs font-medium text-slate-700 dark:text-slate-300">
                APK size (MB)
              </label>
              <input
                type="number"
                min={4}
                max={2048}
                value={sizeMB}
                onChange={(e) => setSizeMB(Number(e.target.value))}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 font-mono text-xs text-slate-900 focus:border-[#057A55] focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
              />
            </div>
          </div>

          <div className="space-y-1.5">
            <label className="text-xs font-medium text-slate-700 dark:text-slate-300">
              Icon color
            </label>
            <div className="flex items-center gap-2">
              {COLOR_SWATCHES.map((hex) => (
                <button
                  key={hex}
                  type="button"
                  onClick={() => setAccentColor(hex)}
                  style={{ backgroundColor: hex }}
                  aria-label={`Select color ${hex}`}
                  className={`h-7 w-7 rounded-lg cursor-pointer transition-transform ${
                    accentColor === hex ? 'ring-2 ring-offset-2 ring-slate-900 scale-105 dark:ring-white' : ''
                  }`}
                />
              ))}
            </div>
          </div>

          <div className="flex items-center justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={onClose}
              className="rounded-lg border border-slate-300 px-4 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-300 cursor-pointer"
            >
              Cancel
            </button>
            <button
              type="submit"
              className="rounded-lg bg-[#057A55] px-4 py-2 text-xs font-semibold text-white hover:bg-[#046C4E] cursor-pointer"
            >
              Install APK
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
