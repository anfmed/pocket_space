import { useEffect, useRef, useState } from 'react';
import {
  Grid2x2,
  Layers,
  Shield,
  ShoppingBag,
  Smartphone,
} from 'lucide-react';
import { WALLPAPER_OPTIONS } from './data/catalog';
import {
  AppCategory,
  AppPermissions,
  CatalogApp,
  InstalledAppRecord,
  InstallJob,
  IsolationConfig,
  VirtualFileItem,
  VirtualSpace,
  WorkspaceTab,
} from './types';
import {
  formatTimeNow,
  loadSpaces,
  loadTheme,
  saveSpaces,
  saveTheme,
} from './utils/storage';
import { InstalledAppsPanel } from './components/InstalledAppsPanel';
import { IsolationPanel } from './components/IsolationPanel';
import { CreateSpaceModal, SideloadApkModal } from './components/Modals';
import { PlayStoreView } from './components/PlayStoreView';
import { SpaceInspector } from './components/SpaceInspector';
import { SpaceSidebar } from './components/SpaceSidebar';
import { TopBar } from './components/TopBar';
import { VirtualDevice } from './components/VirtualDevice';

export default function App() {
  const [spaces, setSpaces] = useState<VirtualSpace[]>(() => loadSpaces());
  const [activeSpaceId, setActiveSpaceId] = useState<string>(
    () => loadSpaces()[0]?.id || 'space-personal'
  );
  const [activeTab, setActiveTab] = useState<WorkspaceTab>('workspace');
  const [deviceAppId, setDeviceAppId] = useState<string | null>(null);
  const [theme, setTheme] = useState<'light' | 'dark'>(() => loadTheme());
  const [createModalOpen, setCreateModalOpen] = useState(false);
  const [sideloadModalOpen, setSideloadModalOpen] = useState(false);
  const [installJobs, setInstallJobs] = useState<Record<string, InstallJob>>({});
  const [toast, setToast] = useState<string | null>(null);

  const timersRef = useRef<number[]>([]);

  useEffect(() => {
    saveSpaces(spaces);
  }, [spaces]);

  useEffect(() => {
    saveTheme(theme);
    const root = document.documentElement;
    if (theme === 'dark') {
      root.classList.add('dark');
    } else {
      root.classList.remove('dark');
    }
  }, [theme]);

  useEffect(() => {
    return () => {
      timersRef.current.forEach((id) => window.clearTimeout(id));
    };
  }, []);

  const showToast = (msg: string) => {
    setToast(msg);
    const t = window.setTimeout(() => {
      setToast((curr) => (curr === msg ? null : curr));
    }, 2800);
    timersRef.current.push(t);
  };

  const activeSpace =
    spaces.find((s) => s.id === activeSpaceId) || spaces[0];

  const updateSpace = (
    spaceId: string,
    updater: (s: VirtualSpace) => VirtualSpace
  ) => {
    setSpaces((prev) =>
      prev.map((s) => (s.id === spaceId ? updater(s) : s))
    );
  };

  const pushActivity = (space: VirtualSpace, action: string, detail: string) => ({
    ...space,
    activity: [
      {
        id: `act-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
        action,
        detail,
        timestamp: formatTimeNow(),
      },
      ...space.activity.slice(0, 19),
    ],
  });

  const handleSelectSpace = (id: string) => {
    setActiveSpaceId(id);
    setDeviceAppId(null);
  };

  const handleCreateSpace = (payload: {
    name: string;
    purpose: string;
    googleAccount: string | null;
    wallpaperId: string;
    storageQuotaGB: number;
  }) => {
    const wp =
      WALLPAPER_OPTIONS.find((w) => w.id === payload.wallpaperId) ||
      WALLPAPER_OPTIONS[0];
    const id = `space-${Date.now().toString(36)}`;
    const newSpace: VirtualSpace = {
      id,
      name: payload.name,
      purpose: payload.purpose,
      wallpaperUrl: wp.url,
      wallpaperId: wp.id,
      accentColor: '#057A55',
      googleAccount: payload.googleAccount,
      playServicesReady: true,
      createdAt: new Date().toISOString(),
      storageQuotaGB: payload.storageQuotaGB,
      isolation: {
        isolateStorage: true,
        isolateClipboard: true,
        hideHostApps: true,
        separateGoogleServices: true,
        blockHostContacts: true,
        virtualRegion: 'Bangladesh (BD)',
        deviceModel: 'Pixel 9 Pro',
        androidVersion: 'Android 15',
        requirePinOnOpen: false,
        pinCode: '2480',
      },
      installedApps: [],
      files: [
        {
          id: `f-init-${Date.now()}`,
          name: 'play-services-core.dat',
          path: '/Android/obb',
          type: 'data',
          sizeMB: 42.0,
          modifiedAt: formatTimeNow().split(' ')[0],
        },
      ],
      browserHistory: [],
      activity: [
        {
          id: `act-init-${Date.now()}`,
          action: 'Space initialized',
          detail: 'Play Store pre-installed and isolated from host & Work Profile',
          timestamp: formatTimeNow(),
        },
      ],
    };

    setSpaces((prev) => [...prev, newSpace]);
    setActiveSpaceId(id);
    setDeviceAppId(null);
    setActiveTab('workspace');
    showToast(`${payload.name} created with Play Store pre-installed`);
  };

  const handleDeleteSpace = (id: string) => {
    if (spaces.length <= 1) return;
    const target = spaces.find((s) => s.id === id);
    setSpaces((prev) => {
      const next = prev.filter((s) => s.id !== id);
      if (activeSpaceId === id && next[0]) {
        setActiveSpaceId(next[0].id);
        setDeviceAppId(null);
      }
      return next;
    });
    if (target) showToast(`Removed ${target.name}`);
  };

  const handleInstallCatalogApp = (spaceId: string, app: CatalogApp) => {
    const jobKey = `${spaceId}:${app.id}`;
    if (installJobs[jobKey]) return;

    const targetSpace = spaces.find((s) => s.id === spaceId);
    if (!targetSpace) return;
    if (targetSpace.installedApps.some((a) => a.appId === app.id)) return;

    setInstallJobs((prev) => ({
      ...prev,
      [jobKey]: {
        spaceId,
        appId: app.id,
        name: app.name,
        phase: 'downloading',
        progress: 14,
      },
    }));

    const steps: { delay: number; phase: InstallJob['phase']; progress: number }[] = [
      { delay: 220, phase: 'downloading', progress: 48 },
      { delay: 460, phase: 'downloading', progress: 79 },
      { delay: 720, phase: 'verifying', progress: 91 },
      { delay: 980, phase: 'installing', progress: 98 },
    ];

    steps.forEach((step) => {
      const t = window.setTimeout(() => {
        setInstallJobs((prev) => {
          const curr = prev[jobKey];
          if (!curr) return prev;
          return {
            ...prev,
            [jobKey]: { ...curr, phase: step.phase, progress: step.progress },
          };
        });
      }, step.delay);
      timersRef.current.push(t);
    });

    const doneTimer = window.setTimeout(() => {
      const newRecord: InstalledAppRecord = {
        appId: app.id,
        packageId: app.packageId,
        name: app.name,
        developer: app.developer,
        category: app.category,
        version: app.version,
        sizeMB: app.sizeMB,
        cacheMB: 8,
        dataMB: 16,
        installedAt: new Date().toISOString(),
        source: 'playstore',
        accentColor: app.accentColor,
        iconBg: app.iconBg,
        glyph: app.glyph,
        permissions: { ...app.defaultPermissions },
        sandboxNotes: app.category === 'Productivity' ? [] : undefined,
        sandboxMessages: app.category === 'Messaging' ? [] : undefined,
      };

      updateSpace(spaceId, (s) => {
        if (s.installedApps.some((a) => a.appId === app.id)) return s;
        return pushActivity(
          { ...s, installedApps: [...s.installedApps, newRecord] },
          `Installed ${app.name}`,
          `Installed via space Play Store (${app.sizeMB} MB)`
        );
      });

      setInstallJobs((prev) => {
        const next = { ...prev };
        delete next[jobKey];
        return next;
      });
      showToast(`${app.name} installed in ${targetSpace.name}`);
    }, 1240);

    timersRef.current.push(doneTimer);
  };

  const handleSideloadApk = (
    spaceId: string,
    payload: {
      name: string;
      packageId: string;
      version: string;
      sizeMB: number;
      category: AppCategory;
      accentColor: string;
    }
  ) => {
    const appId = `apk-${Date.now().toString(36)}`;
    const record: InstalledAppRecord = {
      appId,
      packageId: payload.packageId,
      name: payload.name,
      developer: 'Sideloaded APK',
      category: payload.category,
      version: payload.version,
      sizeMB: payload.sizeMB,
      cacheMB: 4,
      dataMB: 10,
      installedAt: new Date().toISOString(),
      source: 'sideload',
      accentColor: payload.accentColor,
      iconBg: payload.accentColor,
      glyph: 'custom',
      permissions: {
        camera: false,
        microphone: false,
        location: false,
        storage: true,
        contacts: false,
        notifications: true,
      },
      sandboxNotes: payload.category === 'Productivity' ? [] : undefined,
      sandboxMessages: payload.category === 'Messaging' ? [] : undefined,
    };

    const apkFile: VirtualFileItem = {
      id: `file-${Date.now().toString(36)}`,
      name: `${payload.name.toLowerCase().replace(/\s+/g, '-')}-${payload.version}.apk`,
      path: '/Download',
      type: 'apk',
      sizeMB: payload.sizeMB,
      modifiedAt: formatTimeNow().split(' ')[0],
      packageHint: payload.packageId,
    };

    updateSpace(spaceId, (s) =>
      pushActivity(
        {
          ...s,
          installedApps: [...s.installedApps, record],
          files: [apkFile, ...s.files],
        },
        `Sideloaded ${payload.name}`,
        `${payload.packageId} (${payload.sizeMB} MB)`
      )
    );
    showToast(`Sideloaded ${payload.name} into ${activeSpace.name}`);
  };

  const handleQuickInstallFromFile = (file: VirtualFileItem) => {
    const cleanName = file.name
      .replace(/\.apk$/i, '')
      .replace(/[-_]+/g, ' ')
      .replace(/\b\w/g, (c) => c.toUpperCase());
    handleSideloadApk(activeSpace.id, {
      name: cleanName,
      packageId: file.packageHint || `com.local.${file.name.replace(/\W+/g, '').toLowerCase()}`,
      version: '1.0.0',
      sizeMB: Math.round(file.sizeMB),
      category: 'Utilities',
      accentColor: '#0F766E',
    });
  };

  const handleUninstallApp = (spaceId: string, appId: string) => {
    const sp = spaces.find((s) => s.id === spaceId);
    const app = sp?.installedApps.find((a) => a.appId === appId);
    updateSpace(spaceId, (s) =>
      pushActivity(
        {
          ...s,
          installedApps: s.installedApps.filter((a) => a.appId !== appId),
        },
        `Uninstalled ${app?.name || 'app'}`,
        `Removed app and isolated data from ${s.name}`
      )
    );
    if (deviceAppId === appId) setDeviceAppId(null);
    if (app) showToast(`Uninstalled ${app.name} from ${sp?.name}`);
  };

  const handleClearAppCache = (spaceId: string, appId: string) => {
    updateSpace(spaceId, (s) => ({
      ...s,
      installedApps: s.installedApps.map((a) =>
        a.appId === appId ? { ...a, cacheMB: 0 } : a
      ),
    }));
    showToast('App cache cleared');
  };

  const handleClearAllCache = (spaceId: string) => {
    updateSpace(spaceId, (s) =>
      pushActivity(
        {
          ...s,
          installedApps: s.installedApps.map((a) => ({ ...a, cacheMB: 0 })),
        },
        'Cleared space cache',
        'Freed temporary files inside this container'
      )
    );
    showToast(`Cleared all cache in ${activeSpace.name}`);
  };

  const handleResetSpace = (spaceId: string) => {
    updateSpace(spaceId, (s) =>
      pushActivity(
        {
          ...s,
          installedApps: [],
          browserHistory: [],
        },
        'Wiped installed apps',
        'Pre-installed Play Store and system utilities kept ready'
      )
    );
    setDeviceAppId(null);
    showToast(`Reset ${activeSpace.name} — Play Store remains pre-installed`);
  };

  const handleToggleIsolation = (key: keyof IsolationConfig) => {
    updateSpace(activeSpace.id, (s) => ({
      ...s,
      isolation: {
        ...s.isolation,
        [key]: !s.isolation[key],
      },
    }));
  };

  const handleTogglePermission = (
    spaceId: string,
    appId: string,
    permission: keyof AppPermissions
  ) => {
    updateSpace(spaceId, (s) => ({
      ...s,
      installedApps: s.installedApps.map((a) =>
        a.appId === appId
          ? {
              ...a,
              permissions: {
                ...a.permissions,
                [permission]: !a.permissions[permission],
              },
            }
          : a
      ),
    }));
  };

  const handleOpenAppFromAnywhere = (spaceId: string, appId: string) => {
    setActiveSpaceId(spaceId);
    setDeviceAppId(appId);
    setActiveTab('workspace');
  };

  const handleSendMessage = (appId: string, text: string) => {
    const d = new Date();
    const time = `${String(d.getHours()).padStart(2, '0')}:${String(
      d.getMinutes()
    ).padStart(2, '0')}`;
    updateSpace(activeSpace.id, (s) => ({
      ...s,
      installedApps: s.installedApps.map((a) =>
        a.appId === appId
          ? {
              ...a,
              sandboxMessages: [
                ...(a.sandboxMessages || []),
                { id: `msg-${Date.now()}`, sender: 'me', text, time },
              ],
            }
          : a
      ),
    }));
  };

  const handleAddNote = (appId: string, text: string) => {
    updateSpace(activeSpace.id, (s) => ({
      ...s,
      installedApps: s.installedApps.map((a) =>
        a.appId === appId
          ? { ...a, sandboxNotes: [text, ...(a.sandboxNotes || [])] }
          : a
      ),
    }));
  };

  const handleRemoveNote = (appId: string, index: number) => {
    updateSpace(activeSpace.id, (s) => ({
      ...s,
      installedApps: s.installedApps.map((a) =>
        a.appId === appId
          ? {
              ...a,
              sandboxNotes: (a.sandboxNotes || []).filter((_, i) => i !== index),
            }
          : a
      ),
    }));
  };

  return (
    <div className="min-h-screen bg-[#F4F5F7] text-[#111827] dark:bg-[#0D1117] dark:text-[#F1F5F9] pb-20 md:pb-10">
      <TopBar
        activeTab={activeTab}
        onSelectTab={setActiveTab}
        onCreateSpace={() => setCreateModalOpen(true)}
      />

      <main className="mx-auto max-w-[1440px] px-4 py-6 sm:px-6 lg:px-8 lg:py-8">
        {/* Compact Active Space Switcher Strip on mobile/tablet */}
        <div className="mb-5 flex items-center gap-2 overflow-x-auto pb-1 lg:hidden clean-scroll">
          {spaces.map((s) => {
            const active = s.id === activeSpace.id;
            return (
              <button
                key={s.id}
                type="button"
                onClick={() => handleSelectSpace(s.id)}
                className={`inline-flex items-center gap-2 rounded-lg px-3 py-1.5 text-xs font-medium whitespace-nowrap shrink-0 cursor-pointer ${
                  active
                    ? 'bg-[#057A55] text-white'
                    : 'border border-slate-200 bg-white text-slate-700 dark:border-slate-800 dark:bg-[#161B22] dark:text-slate-300'
                }`}
              >
                <span>{s.name}</span>
                <span className={active ? 'text-emerald-100' : 'text-slate-400'}>
                  {s.installedApps.length}
                </span>
              </button>
            );
          })}
        </div>

        {/* Workspace Tab: 3-column Studio (Spaces Rail — Live Virtual Device — Space Inspector) */}
        {activeTab === 'workspace' && (
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-12 items-start">
            <div className="hidden lg:block lg:col-span-3">
              <SpaceSidebar
                spaces={spaces}
                activeSpaceId={activeSpace.id}
                theme={theme}
                onSelectSpace={handleSelectSpace}
                onCreateSpace={() => setCreateModalOpen(true)}
                onDeleteSpace={handleDeleteSpace}
                onToggleTheme={() =>
                  setTheme((t) => (t === 'light' ? 'dark' : 'light'))
                }
              />
            </div>

            <section className="lg:col-span-5 flex flex-col items-center">
              {/* Quiet Space Context Heading above device */}
              <div className="mb-4 text-center">
                <h1 className="font-display text-lg font-bold tracking-tight text-slate-900 dark:text-slate-100">
                  {activeSpace.name}
                </h1>
                <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
                  {activeSpace.purpose} · {activeSpace.isolation.deviceModel}
                </p>
              </div>

              <VirtualDevice
                space={activeSpace}
                activeAppId={deviceAppId}
                installJobs={installJobs}
                onOpenApp={setDeviceAppId}
                onInstallApp={(app) =>
                  handleInstallCatalogApp(activeSpace.id, app)
                }
                onUninstallApp={(appId) =>
                  handleUninstallApp(activeSpace.id, appId)
                }
                onUpdateAccount={(email) =>
                  updateSpace(activeSpace.id, (s) =>
                    pushActivity(
                      { ...s, googleAccount: email },
                      email ? 'Google account connected' : 'Google account signed out',
                      email || 'Space Play Store is in guest mode'
                    )
                  )
                }
                onOpenSideload={() => setSideloadModalOpen(true)}
                onExpandStore={() => setActiveTab('store')}
                onUpdateSpace={(updater) => updateSpace(activeSpace.id, updater)}
                onSendMessage={handleSendMessage}
                onAddNote={handleAddNote}
                onRemoveNote={handleRemoveNote}
                onClearAppCache={(appId) =>
                  handleClearAppCache(activeSpace.id, appId)
                }
                onClearAllCache={() => handleClearAllCache(activeSpace.id)}
                onResetSpace={() => handleResetSpace(activeSpace.id)}
                onDeleteFile={(fileId) =>
                  updateSpace(activeSpace.id, (s) => ({
                    ...s,
                    files: s.files.filter((f) => f.id !== fileId),
                  }))
                }
                onQuickInstallApk={handleQuickInstallFromFile}
                onVisitUrl={(title, url) =>
                  updateSpace(activeSpace.id, (s) => ({
                    ...s,
                    browserHistory: [
                      {
                        id: `bh-${Date.now()}`,
                        title,
                        url,
                        visitedAt: 'Just now',
                      },
                      ...s.browserHistory.slice(0, 14),
                    ],
                  }))
                }
                onClearHistory={() =>
                  updateSpace(activeSpace.id, (s) => ({
                    ...s,
                    browserHistory: [],
                  }))
                }
              />
            </section>

            <div className="lg:col-span-4">
              <SpaceInspector
                space={activeSpace}
                onOpenPlayStore={() => setActiveTab('store')}
                onOpenSideload={() => setSideloadModalOpen(true)}
                onToggleIsolation={handleToggleIsolation}
              />
            </div>
          </div>
        )}

        {/* Expanded Pre-installed Play Store Tab */}
        {activeTab === 'store' && (
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-12 items-start">
            <div className="hidden lg:block lg:col-span-3">
              <SpaceSidebar
                spaces={spaces}
                activeSpaceId={activeSpace.id}
                theme={theme}
                onSelectSpace={handleSelectSpace}
                onCreateSpace={() => setCreateModalOpen(true)}
                onDeleteSpace={handleDeleteSpace}
                onToggleTheme={() =>
                  setTheme((t) => (t === 'light' ? 'dark' : 'light'))
                }
              />
            </div>
            <div className="lg:col-span-9 overflow-hidden rounded-2xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-[#161B22] min-h-[720px]">
              <PlayStoreView
                space={activeSpace}
                installJobs={installJobs}
                onInstallApp={(app) =>
                  handleInstallCatalogApp(activeSpace.id, app)
                }
                onOpenApp={(appId) =>
                  handleOpenAppFromAnywhere(activeSpace.id, appId)
                }
                onUninstallApp={(appId) =>
                  handleUninstallApp(activeSpace.id, appId)
                }
                onUpdateAccount={(email) =>
                  updateSpace(activeSpace.id, (s) =>
                    pushActivity(
                      { ...s, googleAccount: email },
                      email ? 'Google account connected' : 'Google account signed out',
                      email || 'Space Play Store is in guest mode'
                    )
                  )
                }
                onOpenSideload={() => setSideloadModalOpen(true)}
              />
            </div>
          </div>
        )}

        {/* Installed Apps Manager Tab */}
        {activeTab === 'apps' && (
          <InstalledAppsPanel
            spaces={spaces}
            activeSpace={activeSpace}
            onOpenAppInSpace={handleOpenAppFromAnywhere}
            onOpenStore={() => setActiveTab('store')}
            onOpenSideload={() => setSideloadModalOpen(true)}
            onClearAppCache={handleClearAppCache}
            onUninstallApp={handleUninstallApp}
            onTogglePermission={handleTogglePermission}
          />
        )}

        {/* Isolation & Container Settings Tab */}
        {activeTab === 'isolation' && (
          <IsolationPanel
            space={activeSpace}
            onUpdateSpace={(updater) => updateSpace(activeSpace.id, updater)}
            onResetSpace={() => handleResetSpace(activeSpace.id)}
          />
        )}
      </main>

      {/* Mobile Bottom Tab Navigation (<= 64px height, within 15% mobile sticky cap) */}
      <nav
        aria-label="Mobile navigation"
        className="fixed bottom-0 inset-x-0 z-30 grid grid-cols-4 border-t border-slate-200 bg-white/95 backdrop-blur-md md:hidden dark:border-slate-800 dark:bg-[#161B22]/95"
      >
        {(
          [
            { id: 'workspace', label: 'Space', icon: Smartphone },
            { id: 'store', label: 'Play Store', icon: ShoppingBag },
            { id: 'apps', label: 'Apps', icon: Grid2x2 },
            { id: 'isolation', label: 'Isolation', icon: Shield },
          ] as { id: WorkspaceTab; label: string; icon: typeof Layers }[]
        ).map((item) => {
          const Icon = item.icon;
          const active = activeTab === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => setActiveTab(item.id)}
              className={`flex flex-col items-center justify-center gap-0.5 py-2.5 min-h-[54px] text-[10px] font-medium cursor-pointer ${
                active
                  ? 'text-[#057A55] dark:text-emerald-400'
                  : 'text-slate-500 dark:text-slate-400'
              }`}
            >
              <Icon size={19} strokeWidth={active ? 2.2 : 1.8} />
              <span>{item.label}</span>
            </button>
          );
        })}
      </nav>

      {/* Modals */}
      <CreateSpaceModal
        open={createModalOpen}
        onClose={() => setCreateModalOpen(false)}
        onCreate={handleCreateSpace}
      />

      <SideloadApkModal
        open={sideloadModalOpen}
        spaceName={activeSpace.name}
        onClose={() => setSideloadModalOpen(false)}
        onInstallApk={(payload) => handleSideloadApk(activeSpace.id, payload)}
      />

      {/* Quiet Toast Feedback */}
      {toast && (
        <div
          role="status"
          aria-live="polite"
          className="fixed bottom-18 left-1/2 z-50 -translate-x-1/2 rounded-xl bg-slate-900 px-4 py-2.5 text-xs font-medium text-white shadow-xl md:bottom-6 dark:bg-slate-100 dark:text-slate-900 whitespace-nowrap"
        >
          {toast}
        </div>
      )}
    </div>
  );
}
