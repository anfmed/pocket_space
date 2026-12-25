import { Moon, Plus, Sun, Trash2 } from 'lucide-react';
import { VirtualSpace } from '../types';
import { formatStorage, getSpaceStorageMB } from '../utils/storage';

interface SpaceSidebarProps {
  spaces: VirtualSpace[];
  activeSpaceId: string;
  theme: 'light' | 'dark';
  onSelectSpace: (id: string) => void;
  onCreateSpace: () => void;
  onDeleteSpace: (id: string) => void;
  onToggleTheme: () => void;
}

export function SpaceSidebar({
  spaces,
  activeSpaceId,
  theme,
  onSelectSpace,
  onCreateSpace,
  onDeleteSpace,
  onToggleTheme,
}: SpaceSidebarProps) {
  return (
    <aside className="flex flex-col gap-5">
      <div className="rounded-2xl border border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-[#161B22]">
        <div className="flex items-center justify-between mb-3">
          <h2 className="font-display text-sm font-semibold text-slate-900 dark:text-slate-100">
            Virtual Spaces
          </h2>
          <span className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
            {spaces.length} total
          </span>
        </div>

        <p className="mb-3 text-xs leading-relaxed text-slate-500 dark:text-slate-400">
          Standalone containers with a pre-installed Play Store — separate from Android Work Profile.
        </p>

        <div className="space-y-1.5">
          {spaces.map((space) => {
            const active = space.id === activeSpaceId;
            const storage = getSpaceStorageMB(space);
            const pct = Math.min(
              100,
              Math.round((storage.totalMB / (space.storageQuotaGB * 1024)) * 100)
            );
            return (
              <div
                key={space.id}
                className={`group rounded-xl border transition-colors ${
                  active
                    ? 'border-[#057A55]/40 bg-[#ECFDF5]/60 dark:border-emerald-500/40 dark:bg-emerald-950/25'
                    : 'border-transparent hover:border-slate-200 hover:bg-slate-50 dark:hover:border-slate-800 dark:hover:bg-slate-900/50'
                }`}
              >
                <div className="flex items-start justify-between gap-2 p-2.5">
                  <button
                    type="button"
                    onClick={() => onSelectSpace(space.id)}
                    className="flex min-w-0 flex-1 items-start gap-2.5 text-left cursor-pointer"
                  >
                    <img
                      src={space.wallpaperUrl}
                      alt=""
                      referrerPolicy="no-referrer"
                      className="mt-0.5 h-9 w-7 rounded-md object-cover shrink-0 ring-1 ring-slate-900/10"
                    />
                    <div className="min-w-0 flex-1">
                      <div
                        className={`truncate text-sm font-semibold ${
                          active
                            ? 'text-[#046C4E] dark:text-emerald-300'
                            : 'text-slate-900 dark:text-slate-100'
                        }`}
                      >
                        {space.name}
                      </div>
                      <div className="mt-0.5 truncate text-[11px] text-slate-500 dark:text-slate-400 tabular-nums">
                        {space.installedApps.length} apps · {formatStorage(storage.totalMB)}
                      </div>
                      <div className="mt-1.5 h-1 w-full overflow-hidden rounded-full bg-slate-200/80 dark:bg-slate-800">
                        <div
                          className="h-full bg-[#057A55] dark:bg-emerald-500"
                          style={{ width: `${Math.max(4, pct)}%` }}
                        />
                      </div>
                    </div>
                  </button>
                  {spaces.length > 1 && (
                    <button
                      type="button"
                      onClick={() => onDeleteSpace(space.id)}
                      title={`Delete ${space.name}`}
                      aria-label={`Delete ${space.name}`}
                      className="mt-0.5 rounded-md p-1 text-slate-400 opacity-0 transition-opacity hover:bg-red-50 hover:text-red-600 group-hover:opacity-100 focus-visible:opacity-100 dark:hover:bg-red-950/40 dark:hover:text-red-400 cursor-pointer"
                    >
                      <Trash2 size={13} />
                    </button>
                  )}
                </div>
              </div>
            );
          })}
        </div>

        <button
          type="button"
          onClick={onCreateSpace}
          className="mt-3 flex w-full items-center justify-center gap-1.5 rounded-lg border border-dashed border-slate-300 px-3 py-2 text-xs font-medium text-slate-700 transition-colors hover:border-[#057A55] hover:text-[#057A55] dark:border-slate-700 dark:text-slate-300 dark:hover:border-emerald-500 dark:hover:text-emerald-400 cursor-pointer"
        >
          <Plus size={14} />
          <span>Create another space</span>
        </button>
      </div>

      {/* Subtle Workspace Display Control */}
      <div className="flex items-center justify-between rounded-2xl border border-slate-200 bg-white px-4 py-3 dark:border-slate-800 dark:bg-[#161B22]">
        <span className="text-xs font-medium text-slate-700 dark:text-slate-300">
          Appearance
        </span>
        <button
          type="button"
          onClick={onToggleTheme}
          className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 dark:hover:bg-slate-800 cursor-pointer"
        >
          {theme === 'light' ? (
            <>
              <Moon size={13} />
              <span>Dark</span>
            </>
          ) : (
            <>
              <Sun size={13} />
              <span>Light</span>
            </>
          )}
        </button>
      </div>
    </aside>
  );
}
