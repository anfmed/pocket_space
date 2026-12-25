import { ExternalLink, PackagePlus, ShieldCheck } from 'lucide-react';
import { IsolationConfig, VirtualSpace } from '../types';
import { formatStorage, getSpaceStorageMB } from '../utils/storage';
import { PlayStoreMark } from './AppIcon';

interface SpaceInspectorProps {
  space: VirtualSpace;
  onOpenPlayStore: () => void;
  onOpenSideload: () => void;
  onToggleIsolation: (key: keyof IsolationConfig) => void;
}

const QUICK_TOGGLES: {
  key: 'isolateStorage' | 'isolateClipboard' | 'hideHostApps' | 'blockHostContacts';
  label: string;
  desc: string;
}[] = [
  {
    key: 'isolateStorage',
    label: 'Isolate storage',
    desc: 'Keep app files inside /virtual container',
  },
  {
    key: 'isolateClipboard',
    label: 'Isolate clipboard',
    desc: 'Block copy/paste leak to host apps',
  },
  {
    key: 'hideHostApps',
    label: 'Hide host apps',
    desc: 'Prevent scanning installed device apps',
  },
  {
    key: 'blockHostContacts',
    label: 'Block host contacts',
    desc: 'Use empty address book in this space',
  },
];

export function SpaceInspector({
  space,
  onOpenPlayStore,
  onOpenSideload,
  onToggleIsolation,
}: SpaceInspectorProps) {
  const storage = getSpaceStorageMB(space);
  const quotaMB = space.storageQuotaGB * 1024;
  const usedPct = Math.min(100, Math.round((storage.totalMB / quotaMB) * 100));

  return (
    <aside className="flex flex-col gap-5">
      {/* Play Store Status Card */}
      <div className="rounded-2xl border border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-[#161B22]">
        <div className="flex items-start justify-between gap-2">
          <div className="flex items-center gap-2.5 min-w-0">
            <div className="flex h-9 w-9 items-center justify-center rounded-xl border border-slate-200 bg-white dark:border-slate-700 shrink-0">
              <PlayStoreMark size={20} />
            </div>
            <div className="min-w-0">
              <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-slate-100 truncate">
                Play Store pre-installed
              </h3>
              <p className="text-xs text-slate-500 dark:text-slate-400 truncate">
                {space.googleAccount || 'No account signed in'}
              </p>
            </div>
          </div>
        </div>

        <div className="mt-4 flex flex-col gap-2">
          <button
            type="button"
            onClick={onOpenPlayStore}
            className="inline-flex w-full items-center justify-center gap-1.5 rounded-lg bg-[#057A55] px-4 py-2 text-xs font-semibold text-white transition-colors hover:bg-[#046C4E] cursor-pointer"
          >
            <ExternalLink size={13} />
            <span>Open full Play Store</span>
          </button>
          <button
            type="button"
            onClick={onOpenSideload}
            className="inline-flex w-full items-center justify-center gap-1.5 rounded-lg border border-slate-200 bg-white px-4 py-2 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 dark:hover:bg-slate-800 cursor-pointer"
          >
            <PackagePlus size={13} />
            <span>Sideload APK into space</span>
          </button>
        </div>
      </div>

      {/* Container Storage */}
      <div className="rounded-2xl border border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-[#161B22]">
        <div className="flex items-center justify-between">
          <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-slate-100">
            Space storage
          </h3>
          <span className="font-mono text-xs text-slate-600 dark:text-slate-300 tabular-nums">
            {formatStorage(storage.totalMB)} / {space.storageQuotaGB} GB
          </span>
        </div>
        <div className="mt-2.5 h-2 w-full overflow-hidden rounded-full bg-slate-100 dark:bg-slate-800">
          <div
            className="h-full bg-[#057A55] dark:bg-emerald-500 transition-all duration-200"
            style={{ width: `${Math.max(4, usedPct)}%` }}
          />
        </div>
        <dl className="mt-3 grid grid-cols-2 gap-x-4 gap-y-1.5 text-xs tabular-nums">
          <div className="flex justify-between">
            <dt className="text-slate-500 dark:text-slate-400">Apps</dt>
            <dd className="font-medium text-slate-800 dark:text-slate-200">
              {formatStorage(storage.appsMB)}
            </dd>
          </div>
          <div className="flex justify-between">
            <dt className="text-slate-500 dark:text-slate-400">App data</dt>
            <dd className="font-medium text-slate-800 dark:text-slate-200">
              {formatStorage(storage.dataMB)}
            </dd>
          </div>
          <div className="flex justify-between">
            <dt className="text-slate-500 dark:text-slate-400">Cache</dt>
            <dd className="font-medium text-slate-800 dark:text-slate-200">
              {formatStorage(storage.cacheMB)}
            </dd>
          </div>
          <div className="flex justify-between">
            <dt className="text-slate-500 dark:text-slate-400">Base OS</dt>
            <dd className="font-medium text-slate-800 dark:text-slate-200">
              {formatStorage(storage.systemMB)}
            </dd>
          </div>
        </dl>
      </div>

      {/* Isolation Controls */}
      <div className="rounded-2xl border border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-[#161B22]">
        <div className="flex items-center gap-2 mb-3">
          <ShieldCheck size={16} className="text-[#057A55] dark:text-emerald-400" />
          <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-slate-100">
            Isolation rules
          </h3>
        </div>
        <div className="divide-y divide-slate-100 dark:divide-slate-800">
          {QUICK_TOGGLES.map((t) => {
            const enabled = space.isolation[t.key];
            return (
              <div
                key={t.key}
                className="flex items-center justify-between gap-3 py-2.5 first:pt-0 last:pb-0"
              >
                <div className="min-w-0">
                  <div className="text-xs font-medium text-slate-900 dark:text-slate-100">
                    {t.label}
                  </div>
                  <div className="text-[11px] text-slate-500 dark:text-slate-400 truncate">
                    {t.desc}
                  </div>
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={enabled}
                  aria-label={t.label}
                  onClick={() => onToggleIsolation(t.key)}
                  className={`relative h-5 w-9 rounded-full transition-colors shrink-0 cursor-pointer ${
                    enabled ? 'bg-[#057A55]' : 'bg-slate-300 dark:bg-slate-700'
                  }`}
                >
                  <span
                    className={`absolute top-0.5 left-0.5 h-4 w-4 rounded-full bg-white shadow-xs transition-transform ${
                      enabled ? 'translate-x-4' : 'translate-x-0'
                    }`}
                  />
                </button>
              </div>
            );
          })}
        </div>
      </div>

      {/* Recent Space Activity */}
      <div className="rounded-2xl border border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-[#161B22]">
        <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-slate-100 mb-2.5">
          Recent activity
        </h3>
        <div className="divide-y divide-slate-100 dark:divide-slate-800">
          {space.activity.slice(0, 4).map((item) => (
            <div key={item.id} className="py-2 first:pt-0 last:pb-0">
              <div className="text-xs font-medium text-slate-800 dark:text-slate-200">
                {item.action}
              </div>
              <div className="mt-0.5 text-[11px] text-slate-500 dark:text-slate-400 tabular-nums">
                {item.detail}
              </div>
            </div>
          ))}
        </div>
      </div>
    </aside>
  );
}
