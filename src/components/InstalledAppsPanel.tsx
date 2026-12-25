import { useMemo, useState } from 'react';
import {
  ExternalLink,
  PackagePlus,
  RotateCcw,
  Search,
  SlidersHorizontal,
  Trash2,
} from 'lucide-react';
import { AppPermissions, InstalledAppRecord, VirtualSpace } from '../types';
import { formatStorage } from '../utils/storage';
import { AppIcon } from './AppIcon';

interface InstalledAppsPanelProps {
  spaces: VirtualSpace[];
  activeSpace: VirtualSpace;
  onOpenAppInSpace: (spaceId: string, appId: string) => void;
  onOpenStore: () => void;
  onOpenSideload: () => void;
  onClearAppCache: (spaceId: string, appId: string) => void;
  onUninstallApp: (spaceId: string, appId: string) => void;
  onTogglePermission: (
    spaceId: string,
    appId: string,
    permission: keyof AppPermissions
  ) => void;
}

const PERM_LABELS: { key: keyof AppPermissions; label: string }[] = [
  { key: 'camera', label: 'Camera' },
  { key: 'microphone', label: 'Mic' },
  { key: 'location', label: 'Location' },
  { key: 'storage', label: 'Storage' },
  { key: 'contacts', label: 'Contacts' },
  { key: 'notifications', label: 'Alerts' },
];

export function InstalledAppsPanel({
  spaces,
  activeSpace,
  onOpenAppInSpace,
  onOpenStore,
  onOpenSideload,
  onClearAppCache,
  onUninstallApp,
  onTogglePermission,
}: InstalledAppsPanelProps) {
  const [scope, setScope] = useState<'active' | 'all'>('active');
  const [query, setQuery] = useState('');
  const [selectedPermApp, setSelectedPermApp] = useState<{
    spaceId: string;
    appId: string;
  } | null>(null);

  const rows = useMemo(() => {
    const targetSpaces = scope === 'active' ? [activeSpace] : spaces;
    const list: { space: VirtualSpace; app: InstalledAppRecord }[] = [];
    targetSpaces.forEach((s) => {
      s.installedApps.forEach((app) => list.push({ space: s, app }));
    });
    const q = query.trim().toLowerCase();
    if (!q) return list;
    return list.filter(
      ({ app, space }) =>
        app.name.toLowerCase().includes(q) ||
        app.packageId.toLowerCase().includes(q) ||
        space.name.toLowerCase().includes(q)
    );
  }, [activeSpace, spaces, scope, query]);

  const activePermRecord = selectedPermApp
    ? rows.find(
        (r) =>
          r.space.id === selectedPermApp.spaceId &&
          r.app.appId === selectedPermApp.appId
      )
    : null;

  return (
    <div className="space-y-6">
      {/* Header Row */}
      <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="font-display text-2xl font-bold tracking-tight text-slate-900 dark:text-slate-100">
            Installed Apps
          </h1>
          <p className="mt-1 text-sm text-slate-600 dark:text-slate-400">
            Manage permissions, cache, and separate instances across your standalone virtual spaces.
          </p>
        </div>
        <div className="flex items-center gap-2 shrink-0">
          <button
            type="button"
            onClick={onOpenSideload}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 dark:hover:bg-slate-800 whitespace-nowrap cursor-pointer"
          >
            <PackagePlus size={14} />
            <span>Sideload APK</span>
          </button>
          <button
            type="button"
            onClick={onOpenStore}
            className="inline-flex items-center gap-1.5 rounded-lg bg-[#057A55] px-4 py-2 text-xs font-semibold text-white hover:bg-[#046C4E] whitespace-nowrap cursor-pointer"
          >
            <span>Install from Play Store</span>
          </button>
        </div>
      </div>

      {/* Filter & Search Bar */}
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="inline-flex items-center gap-1 rounded-lg bg-slate-200/70 p-1 dark:bg-slate-800 self-start">
          <button
            type="button"
            onClick={() => setScope('active')}
            className={`rounded-md px-3 py-1.5 text-xs font-medium transition-colors whitespace-nowrap cursor-pointer ${
              scope === 'active'
                ? 'bg-white text-slate-900 shadow-xs dark:bg-[#161B22] dark:text-slate-100'
                : 'text-slate-600 hover:text-slate-900 dark:text-slate-400 dark:hover:text-slate-200'
            }`}
          >
            {activeSpace.name} ({activeSpace.installedApps.length})
          </button>
          <button
            type="button"
            onClick={() => setScope('all')}
            className={`rounded-md px-3 py-1.5 text-xs font-medium transition-colors whitespace-nowrap cursor-pointer ${
              scope === 'all'
                ? 'bg-white text-slate-900 shadow-xs dark:bg-[#161B22] dark:text-slate-100'
                : 'text-slate-600 hover:text-slate-900 dark:text-slate-400 dark:hover:text-slate-200'
            }`}
          >
            All spaces ({spaces.reduce((n, s) => n + s.installedApps.length, 0)})
          </button>
        </div>

        <div className="relative w-full sm:w-72">
          <Search
            size={15}
            className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-400"
          />
          <input
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Filter by app or package ID"
            className="w-full rounded-lg border border-slate-200 bg-white pl-9 pr-3 py-2 text-xs text-slate-900 placeholder:text-slate-400 focus:border-[#057A55] focus:outline-none dark:border-slate-700 dark:bg-[#161B22] dark:text-slate-100"
          />
        </div>
      </div>

      {/* Apps Table */}
      <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-[#161B22]">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead>
              <tr className="border-b border-slate-200 bg-slate-50/70 text-xs font-medium text-slate-500 dark:border-slate-800 dark:bg-slate-900/50 dark:text-slate-400">
                <th className="px-4 py-3">Application</th>
                {scope === 'all' && <th className="px-4 py-3">Space</th>}
                <th className="px-4 py-3">Source</th>
                <th className="px-4 py-3 text-right">Storage</th>
                <th className="px-4 py-3 text-right">Cache</th>
                <th className="px-4 py-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {rows.length === 0 ? (
                <tr>
                  <td
                    colSpan={scope === 'all' ? 6 : 5}
                    className="px-4 py-12 text-center"
                  >
                    <p className="text-sm font-medium text-slate-700 dark:text-slate-200">
                      No apps installed matching your filter
                    </p>
                    <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
                      Pre-installed system apps (Play Store, Files, Browser, Settings) are always available inside each space.
                    </p>
                    <button
                      type="button"
                      onClick={onOpenStore}
                      className="mt-4 rounded-lg bg-[#057A55] px-4 py-2 text-xs font-semibold text-white hover:bg-[#046C4E] cursor-pointer"
                    >
                      Open Play Store
                    </button>
                  </td>
                </tr>
              ) : (
                rows.map(({ space, app }) => {
                  const total = app.sizeMB + app.dataMB + app.cacheMB;
                  const permOpen =
                    selectedPermApp?.spaceId === space.id &&
                    selectedPermApp?.appId === app.appId;
                  return (
                    <tr
                      key={`${space.id}:${app.appId}`}
                      className="transition-colors hover:bg-slate-50/70 dark:hover:bg-slate-900/40"
                    >
                      <td className="px-4 py-3">
                        <div className="flex items-center gap-3">
                          <AppIcon glyph={app.glyph} bg={app.iconBg} size="sm" />
                          <div className="min-w-0">
                            <div className="font-semibold text-slate-900 dark:text-slate-100 truncate">
                              {app.name}
                            </div>
                            <div className="font-mono text-[11px] text-slate-500 dark:text-slate-400 truncate">
                              {app.packageId} · v{app.version}
                            </div>
                          </div>
                        </div>
                      </td>
                      {scope === 'all' && (
                        <td className="px-4 py-3 text-xs text-slate-700 dark:text-slate-300 whitespace-nowrap">
                          {space.name}
                        </td>
                      )}
                      <td className="px-4 py-3 text-xs text-slate-600 dark:text-slate-400 whitespace-nowrap">
                        {app.source === 'sideload' ? 'Sideloaded APK' : 'Play Store'}
                      </td>
                      <td className="px-4 py-3 text-right font-mono text-xs text-slate-800 dark:text-slate-200 tabular-nums whitespace-nowrap">
                        {formatStorage(total)}
                      </td>
                      <td className="px-4 py-3 text-right font-mono text-xs text-slate-500 dark:text-slate-400 tabular-nums whitespace-nowrap">
                        {app.cacheMB} MB
                      </td>
                      <td className="px-4 py-3">
                        <div className="flex items-center justify-end gap-1">
                          <button
                            type="button"
                            onClick={() => onOpenAppInSpace(space.id, app.appId)}
                            title="Open inside virtual space"
                            className="inline-flex items-center gap-1 rounded-md bg-slate-100 px-2.5 py-1.5 text-xs font-medium text-slate-800 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-100 dark:hover:bg-slate-700 cursor-pointer"
                          >
                            <ExternalLink size={12} />
                            <span>Open</span>
                          </button>
                          <button
                            type="button"
                            onClick={() =>
                              setSelectedPermApp(
                                permOpen ? null : { spaceId: space.id, appId: app.appId }
                              )
                            }
                            title="Permissions"
                            aria-label={`Manage permissions for ${app.name}`}
                            className={`rounded-md p-1.5 cursor-pointer ${
                              permOpen
                                ? 'bg-[#057A55]/10 text-[#057A55] dark:text-emerald-400'
                                : 'text-slate-500 hover:bg-slate-100 hover:text-slate-800 dark:hover:bg-slate-800'
                            }`}
                          >
                            <SlidersHorizontal size={14} />
                          </button>
                          <button
                            type="button"
                            onClick={() => onClearAppCache(space.id, app.appId)}
                            title="Clear cache"
                            aria-label={`Clear cache for ${app.name}`}
                            className="rounded-md p-1.5 text-slate-500 hover:bg-slate-100 hover:text-slate-800 dark:hover:bg-slate-800 cursor-pointer"
                          >
                            <RotateCcw size={14} />
                          </button>
                          <button
                            type="button"
                            onClick={() => onUninstallApp(space.id, app.appId)}
                            title="Uninstall"
                            aria-label={`Uninstall ${app.name}`}
                            className="rounded-md p-1.5 text-slate-400 hover:bg-red-50 hover:text-red-600 dark:hover:bg-red-950/40 dark:hover:text-red-400 cursor-pointer"
                          >
                            <Trash2 size={14} />
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Interactive Permission Editor */}
      {activePermRecord && (
        <div className="rounded-2xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-[#161B22]">
          <div className="flex flex-wrap items-center justify-between gap-2 pb-3 border-b border-slate-100 dark:border-slate-800">
            <div className="flex items-center gap-2.5">
              <AppIcon
                glyph={activePermRecord.app.glyph}
                bg={activePermRecord.app.iconBg}
                size="sm"
              />
              <div>
                <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-slate-100">
                  {activePermRecord.app.name} permissions
                </h3>
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  Scoped exclusively to {activePermRecord.space.name}
                </p>
              </div>
            </div>
            <button
              type="button"
              onClick={() => setSelectedPermApp(null)}
              className="text-xs font-medium text-slate-500 hover:text-slate-800 dark:hover:text-slate-200 cursor-pointer"
            >
              Done
            </button>
          </div>
          <div className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6">
            {PERM_LABELS.map((perm) => {
              const allowed = activePermRecord.app.permissions[perm.key];
              return (
                <button
                  key={perm.key}
                  type="button"
                  onClick={() =>
                    onTogglePermission(
                      activePermRecord.space.id,
                      activePermRecord.app.appId,
                      perm.key
                    )
                  }
                  className={`flex flex-col items-start rounded-xl border p-3 text-left transition-colors cursor-pointer ${
                    allowed
                      ? 'border-[#057A55]/40 bg-[#ECFDF5]/60 dark:border-emerald-500/40 dark:bg-emerald-950/30'
                      : 'border-slate-200 bg-slate-50 dark:border-slate-700 dark:bg-slate-900'
                  }`}
                >
                  <span className="text-xs font-semibold text-slate-900 dark:text-slate-100">
                    {perm.label}
                  </span>
                  <span
                    className={`mt-1 text-[11px] font-medium ${
                      allowed
                        ? 'text-[#057A55] dark:text-emerald-400'
                        : 'text-slate-500 dark:text-slate-400'
                    }`}
                  >
                    {allowed ? 'Allowed' : 'Blocked'}
                  </span>
                </button>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
}
