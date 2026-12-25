import { Download, Lock, RotateCcw, Shield, Smartphone } from 'lucide-react';
import { DEVICE_PRESETS, VIRTUAL_REGIONS } from '../data/catalog';
import { IsolationConfig, VirtualSpace } from '../types';
import { exportSpaceToJson } from '../utils/storage';

interface IsolationPanelProps {
  space: VirtualSpace;
  onUpdateSpace: (updater: (s: VirtualSpace) => VirtualSpace) => void;
  onResetSpace: () => void;
}

export function IsolationPanel({
  space,
  onUpdateSpace,
  onResetSpace,
}: IsolationPanelProps) {
  const toggleFlag = (key: keyof IsolationConfig) => {
    onUpdateSpace((s) => ({
      ...s,
      isolation: {
        ...s.isolation,
        [key]: !s.isolation[key],
      },
    }));
  };

  const toggles: {
    key:
      | 'isolateStorage'
      | 'isolateClipboard'
      | 'hideHostApps'
      | 'separateGoogleServices'
      | 'blockHostContacts'
      | 'requirePinOnOpen';
    title: string;
    detail: string;
  }[] = [
    {
      key: 'separateGoogleServices',
      title: 'Dedicated Google Play Services',
      detail:
        'Runs an independent Play Store & Play Games identity bound strictly to this space.',
    },
    {
      key: 'isolateStorage',
      title: 'Virtual filesystem boundary',
      detail:
        'Redirects Download, DCIM, Documents, and Android/obb paths inside /virtual/' +
        space.id +
        '.',
    },
    {
      key: 'hideHostApps',
      title: 'Hide host device package list',
      detail:
        'Apps inside this container cannot inspect apps installed on your primary device.',
    },
    {
      key: 'isolateClipboard',
      title: 'Private clipboard',
      detail:
        'Prevents copied tokens or messages from leaking across spaces or into host apps.',
    },
    {
      key: 'blockHostContacts',
      title: 'Block host contacts sync',
      detail:
        'Supplies an empty contacts provider unless contacts are added inside the space.',
    },
    {
      key: 'requirePinOnOpen',
      title: 'Lock container with PIN',
      detail:
        'Requires a 4-digit PIN whenever opening this space inside the virtual viewport.',
    },
  ];

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-display text-2xl font-bold tracking-tight text-slate-900 dark:text-slate-100">
          Isolation &amp; Container Profile
        </h1>
        <p className="mt-1 text-sm text-slate-600 dark:text-slate-400">
          Configure standalone sandboxing for <strong>{space.name}</strong>. Built as an independent app container — not an Android Work Profile.
        </p>
      </div>

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12 items-start">
        {/* Left: Isolation Switches */}
        <div className="lg:col-span-7 rounded-2xl border border-slate-200 bg-white p-5 sm:p-6 dark:border-slate-800 dark:bg-[#161B22]">
          <div className="flex items-center gap-2 mb-4">
            <Shield size={18} className="text-[#057A55] dark:text-emerald-400" />
            <h2 className="font-display text-base font-semibold text-slate-900 dark:text-slate-100">
              Boundary controls
            </h2>
          </div>

          <div className="divide-y divide-slate-100 dark:divide-slate-800">
            {toggles.map((item) => {
              const checked = space.isolation[item.key];
              return (
                <div
                  key={item.key}
                  className="flex items-start justify-between gap-4 py-3.5 first:pt-0 last:pb-0"
                >
                  <div>
                    <div className="text-sm font-medium text-slate-900 dark:text-slate-100">
                      {item.title}
                    </div>
                    <p className="mt-0.5 text-xs leading-relaxed text-slate-500 dark:text-slate-400">
                      {item.detail}
                    </p>
                  </div>
                  <button
                    type="button"
                    role="switch"
                    aria-checked={checked}
                    aria-label={item.title}
                    onClick={() => toggleFlag(item.key)}
                    className={`relative mt-0.5 h-6 w-11 rounded-full transition-colors shrink-0 cursor-pointer ${
                      checked ? 'bg-[#057A55]' : 'bg-slate-300 dark:bg-slate-700'
                    }`}
                  >
                    <span
                      className={`absolute top-0.5 left-0.5 h-5 w-5 rounded-full bg-white shadow-xs transition-transform ${
                        checked ? 'translate-x-5' : 'translate-x-0'
                      }`}
                    />
                  </button>
                </div>
              );
            })}
          </div>

          {space.isolation.requirePinOnOpen && (
            <div className="mt-4 flex flex-wrap items-center gap-3 rounded-xl border border-slate-200 bg-slate-50 p-3.5 dark:border-slate-700 dark:bg-slate-900">
              <Lock size={15} className="text-[#057A55] dark:text-emerald-400 shrink-0" />
              <label
                htmlFor="container-pin"
                className="text-xs font-medium text-slate-700 dark:text-slate-200"
              >
                Container PIN code
              </label>
              <input
                id="container-pin"
                type="text"
                maxLength={6}
                value={space.isolation.pinCode}
                onChange={(e) =>
                  onUpdateSpace((s) => ({
                    ...s,
                    isolation: {
                      ...s.isolation,
                      pinCode: e.target.value.replace(/\D/g, '').slice(0, 6),
                    },
                  }))
                }
                className="w-28 rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-mono text-xs tracking-widest text-slate-900 focus:border-[#057A55] focus:outline-none dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100"
              />
            </div>
          )}
        </div>

        {/* Right: Device Identity + Backup + Work Profile Comparison */}
        <div className="lg:col-span-5 space-y-5">
          <div className="rounded-2xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-[#161B22] space-y-4">
            <div className="flex items-center gap-2">
              <Smartphone size={17} className="text-[#057A55] dark:text-emerald-400" />
              <h2 className="font-display text-base font-semibold text-slate-900 dark:text-slate-100">
                Virtual device identity
              </h2>
            </div>

            <div className="space-y-1.5">
              <label className="text-xs font-medium text-slate-600 dark:text-slate-300">
                Hardware profile
              </label>
              <select
                value={space.isolation.deviceModel}
                onChange={(e) => {
                  const p = DEVICE_PRESETS.find((d) => d.model === e.target.value);
                  if (!p) return;
                  onUpdateSpace((s) => ({
                    ...s,
                    isolation: {
                      ...s.isolation,
                      deviceModel: p.model,
                      androidVersion: p.androidVersion,
                    },
                  }));
                }}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-[#057A55] focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
              >
                {DEVICE_PRESETS.map((p) => (
                  <option key={p.model} value={p.model}>
                    {p.model} · {p.androidVersion}
                  </option>
                ))}
              </select>
            </div>

            <div className="space-y-1.5">
              <label className="text-xs font-medium text-slate-600 dark:text-slate-300">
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
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-[#057A55] focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
              >
                {VIRTUAL_REGIONS.map((r) => (
                  <option key={r} value={r}>
                    {r}
                  </option>
                ))}
              </select>
            </div>

            <div className="flex items-center gap-2 pt-2 border-t border-slate-100 dark:border-slate-800">
              <button
                type="button"
                onClick={() => exportSpaceToJson(space)}
                className="inline-flex flex-1 items-center justify-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 dark:hover:bg-slate-800 cursor-pointer"
              >
                <Download size={13} />
                <span>Export backup</span>
              </button>
              <button
                type="button"
                onClick={onResetSpace}
                className="inline-flex flex-1 items-center justify-center gap-1.5 rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-xs font-medium text-red-700 hover:bg-red-100 dark:border-red-900/60 dark:bg-red-950/40 dark:text-red-300 cursor-pointer"
              >
                <RotateCcw size={13} />
                <span>Wipe apps</span>
              </button>
            </div>
          </div>

          {/* Standalone vs Work Profile comparison */}
          <div className="rounded-2xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-[#161B22]">
            <h3 className="font-display text-sm font-semibold text-slate-900 dark:text-slate-100 mb-3">
              Why this is not a Work Profile
            </h3>
            <table className="w-full text-xs">
              <thead>
                <tr className="border-b border-slate-200 text-slate-500 dark:border-slate-800 dark:text-slate-400">
                  <th className="py-2 text-left font-medium">Capability</th>
                  <th className="py-2 text-left font-medium">PocketSpace</th>
                  <th className="py-2 text-left font-medium">Work Profile</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                <tr>
                  <td className="py-2 text-slate-600 dark:text-slate-300">Multiple spaces</td>
                  <td className="py-2 font-medium text-[#057A55] dark:text-emerald-400">Unlimited</td>
                  <td className="py-2 text-slate-500">1 per phone</td>
                </tr>
                <tr>
                  <td className="py-2 text-slate-600 dark:text-slate-300">Play Store</td>
                  <td className="py-2 font-medium text-[#057A55] dark:text-emerald-400">Per space</td>
                  <td className="py-2 text-slate-500">Shared MDM</td>
                </tr>
                <tr>
                  <td className="py-2 text-slate-600 dark:text-slate-300">Android DPM</td>
                  <td className="py-2 font-medium text-[#057A55] dark:text-emerald-400">Not used</td>
                  <td className="py-2 text-slate-500">Required</td>
                </tr>
                <tr>
                  <td className="py-2 text-slate-600 dark:text-slate-300">Device identity</td>
                  <td className="py-2 font-medium text-[#057A55] dark:text-emerald-400">Custom</td>
                  <td className="py-2 text-slate-500">Host only</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>

      {/* Transparent Runtime Note */}
      <div className="rounded-xl border border-slate-200 bg-white/80 px-5 py-4 text-xs leading-relaxed text-slate-600 dark:border-slate-800 dark:bg-[#161B22] dark:text-slate-400">
        <strong className="font-semibold text-slate-800 dark:text-slate-200">
          Browser sandbox note:
        </strong>{' '}
        This web application runs an interactive virtual space environment directly in your browser (persisted locally in your browser storage). Running native Android APK binaries with full kernel-level virtualization requires an Android runtime host rather than a standard browser tab.
      </div>
    </div>
  );
}
