import { useMemo, useState } from 'react';
import {
  ArrowLeft,
  Check,
  Download,
  ExternalLink,
  Maximize2,
  PackagePlus,
  Search,
  Star,
  Trash2,
  UserCircle2,
  X,
} from 'lucide-react';
import {
  APP_CATEGORIES,
  PLAY_STORE_CATALOG,
  STORE_HERO_BANNER,
} from '../data/catalog';
import { CatalogApp, InstallJob, VirtualSpace } from '../types';
import { formatStorage } from '../utils/storage';
import { AppIcon, PlayStoreMark } from './AppIcon';

interface PlayStoreViewProps {
  space: VirtualSpace;
  compact?: boolean;
  installJobs: Record<string, InstallJob>;
  onInstallApp: (app: CatalogApp) => void;
  onOpenApp: (appId: string) => void;
  onUninstallApp: (appId: string) => void;
  onUpdateAccount: (email: string | null) => void;
  onOpenSideload: () => void;
  onExpandStore?: () => void;
}

type StoreTab = 'for-you' | 'charts' | 'installed';

export function PlayStoreView({
  space,
  compact = false,
  installJobs,
  onInstallApp,
  onOpenApp,
  onUninstallApp,
  onUpdateAccount,
  onOpenSideload,
  onExpandStore,
}: PlayStoreViewProps) {
  const [storeTab, setStoreTab] = useState<StoreTab>('for-you');
  const [selectedCategory, setSelectedCategory] = useState<string>('All');
  const [query, setQuery] = useState('');
  const [detailApp, setDetailApp] = useState<CatalogApp | null>(null);
  const [accountOpen, setAccountOpen] = useState(false);
  const [accountInput, setAccountInput] = useState(space.googleAccount || '');
  const [bannerError, setBannerError] = useState(false);

  const installedMap = useMemo(() => {
    const map = new Map<string, (typeof space.installedApps)[number]>();
    space.installedApps.forEach((a) => map.set(a.appId, a));
    return map;
  }, [space.installedApps]);

  const filteredCatalog = useMemo(() => {
    const q = query.trim().toLowerCase();
    let list = PLAY_STORE_CATALOG.filter((app) => {
      const matchCategory =
        selectedCategory === 'All' || app.category === selectedCategory;
      const matchQuery =
        !q ||
        app.name.toLowerCase().includes(q) ||
        app.developer.toLowerCase().includes(q) ||
        app.category.toLowerCase().includes(q) ||
        app.packageId.toLowerCase().includes(q);
      return matchCategory && matchQuery;
    });

    if (storeTab === 'charts') {
      list = [...list].sort((a, b) => b.rating - a.rating);
    }
    return list;
  }, [query, selectedCategory, storeTab]);

  const featuredApps = useMemo(
    () => PLAY_STORE_CATALOG.filter((a) => a.featured),
    []
  );

  const getJob = (appId: string) => installJobs[`${space.id}:${appId}`];

  const handleSaveAccount = (e: React.FormEvent) => {
    e.preventDefault();
    const cleaned = accountInput.trim();
    if (!cleaned) {
      onUpdateAccount(null);
    } else {
      onUpdateAccount(cleaned);
    }
    setAccountOpen(false);
  };

  // App Detail View
  if (detailApp) {
    const installed = installedMap.get(detailApp.id);
    const job = getJob(detailApp.id);

    return (
      <div className="flex h-full flex-col bg-white dark:bg-[#161B22]">
        <div className="flex items-center justify-between gap-2 border-b border-slate-200 px-3 py-2.5 dark:border-slate-800 shrink-0">
          <button
            type="button"
            onClick={() => setDetailApp(null)}
            className="inline-flex min-h-[36px] items-center gap-1.5 rounded-lg px-2 text-sm font-medium text-slate-700 hover:bg-slate-100 dark:text-slate-200 dark:hover:bg-slate-800 cursor-pointer"
          >
            <ArrowLeft size={16} />
            <span>Back</span>
          </button>
          <span className="truncate text-xs text-slate-500 dark:text-slate-400">
            {space.name}
          </span>
        </div>

        <div className={`flex-1 overflow-y-auto clean-scroll ${compact ? 'p-4' : 'p-6 lg:p-8'}`}>
          <div className={compact ? 'space-y-5' : 'mx-auto max-w-3xl space-y-6'}>
            <div className="flex items-start gap-4">
              <AppIcon
                glyph={detailApp.glyph}
                bg={detailApp.iconBg}
                size={compact ? 'lg' : 'xl'}
              />
              <div className="min-w-0 flex-1">
                <h3
                  className={`font-display font-bold tracking-tight text-slate-900 dark:text-slate-100 ${
                    compact ? 'text-lg leading-snug' : 'text-2xl'
                  }`}
                >
                  {detailApp.name}
                </h3>
                <p className="mt-0.5 text-sm font-medium text-[#057A55] dark:text-emerald-400">
                  {detailApp.developer}
                </p>
                <p className="mt-1.5 flex flex-wrap items-center gap-x-2 gap-y-0.5 text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                  <span>{detailApp.category}</span>
                  <span aria-hidden="true">·</span>
                  <span>{detailApp.sizeMB} MB</span>
                  <span aria-hidden="true">·</span>
                  <span>v{detailApp.version}</span>
                </p>
              </div>
            </div>

            <div className="grid grid-cols-3 divide-x divide-slate-200 border-y border-slate-200 py-3 text-center dark:divide-slate-800 dark:border-slate-800">
              <div>
                <div className="inline-flex items-center gap-1 text-sm font-semibold text-slate-900 dark:text-slate-100 tabular-nums">
                  <span>{detailApp.rating.toFixed(1)}</span>
                  <Star size={13} className="fill-amber-500 text-amber-500" />
                </div>
                <div className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
                  Rating
                </div>
              </div>
              <div>
                <div className="text-sm font-semibold text-slate-900 dark:text-slate-100 tabular-nums">
                  {detailApp.downloads}
                </div>
                <div className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
                  Downloads
                </div>
              </div>
              <div>
                <div className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                  {detailApp.ageRating}
                </div>
                <div className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
                  Rated for
                </div>
              </div>
            </div>

            {/* Action Buttons */}
            <div className="space-y-2.5">
              {job ? (
                <div className="space-y-2 rounded-xl border border-slate-200 bg-slate-50 p-3 dark:border-slate-700 dark:bg-slate-800/60">
                  <div className="flex items-center justify-between text-xs font-medium text-slate-700 dark:text-slate-200">
                    <span className="capitalize">{job.phase} into {space.name}...</span>
                    <span className="font-mono tabular-nums">{job.progress}%</span>
                  </div>
                  <div className="h-2 w-full overflow-hidden rounded-full bg-slate-200 dark:bg-slate-700">
                    <div
                      className="h-full bg-[#057A55] transition-all duration-150"
                      style={{ width: `${job.progress}%` }}
                    />
                  </div>
                </div>
              ) : installed ? (
                <div className="flex items-center gap-2.5">
                  <button
                    type="button"
                    onClick={() => onUninstallApp(detailApp.id)}
                    className="inline-flex flex-1 min-h-[40px] items-center justify-center gap-1.5 rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 dark:hover:bg-slate-800 cursor-pointer"
                  >
                    <Trash2 size={15} />
                    <span>Uninstall</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => onOpenApp(detailApp.id)}
                    className="inline-flex flex-1 min-h-[40px] items-center justify-center gap-1.5 rounded-lg bg-[#057A55] px-4 py-2 text-sm font-medium text-white hover:bg-[#046C4E] cursor-pointer"
                  >
                    <ExternalLink size={15} />
                    <span>Open</span>
                  </button>
                </div>
              ) : (
                <button
                  type="button"
                  onClick={() => onInstallApp(detailApp)}
                  className="inline-flex w-full min-h-[42px] items-center justify-center gap-2 rounded-lg bg-[#057A55] px-5 py-2.5 text-sm font-semibold text-white transition-colors hover:bg-[#046C4E] cursor-pointer"
                >
                  <Download size={16} />
                  <span>Install in {space.name}</span>
                </button>
              )}

              <p className="text-xs text-slate-500 dark:text-slate-400">
                Installs inside this standalone container only · Separate storage from your host apps and Work Profile.
              </p>
            </div>

            <div className="space-y-2 border-t border-slate-200 pt-4 dark:border-slate-800">
              <h4 className="font-display text-sm font-semibold text-slate-900 dark:text-slate-100">
                About this app
              </h4>
              <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
                {detailApp.description}
              </p>
            </div>

            <div className="space-y-2 border-t border-slate-200 pt-4 dark:border-slate-800">
              <h4 className="font-display text-sm font-semibold text-slate-900 dark:text-slate-100">
                What&apos;s new
              </h4>
              <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
                {detailApp.whatsNew}
              </p>
            </div>

            <div className="space-y-2 border-t border-slate-200 pt-4 dark:border-slate-800">
              <h4 className="font-display text-sm font-semibold text-slate-900 dark:text-slate-100">
                Container package details
              </h4>
              <dl className="grid grid-cols-1 gap-2 text-xs sm:grid-cols-2">
                <div className="flex justify-between gap-2 border-b border-slate-100 pb-1.5 dark:border-slate-800/80">
                  <dt className="text-slate-500 dark:text-slate-400">Package ID</dt>
                  <dd className="font-mono text-slate-800 dark:text-slate-200 truncate">
                    {detailApp.packageId}
                  </dd>
                </div>
                <div className="flex justify-between gap-2 border-b border-slate-100 pb-1.5 dark:border-slate-800/80">
                  <dt className="text-slate-500 dark:text-slate-400">Install path</dt>
                  <dd className="font-mono text-slate-800 dark:text-slate-200 truncate">
                    /virtual/{space.id}/apps
                  </dd>
                </div>
              </dl>
            </div>
          </div>
        </div>
      </div>
    );
  }

  // Main Play Store View
  return (
    <div className="flex h-full flex-col bg-white dark:bg-[#161B22]">
      {/* Store Top Header */}
      <div
        className={`border-b border-slate-200 dark:border-slate-800 shrink-0 ${
          compact ? 'px-3 pt-2.5 pb-2' : 'px-5 pt-4 pb-3 lg:px-8'
        }`}
      >
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 min-w-0">
            <PlayStoreMark size={compact ? 20 : 24} />
            <div className="min-w-0">
              <div
                className={`font-display font-bold tracking-tight text-slate-900 dark:text-slate-100 truncate ${
                  compact ? 'text-sm' : 'text-lg'
                }`}
              >
                Play Store
              </div>
              {!compact && (
                <div className="text-xs text-slate-500 dark:text-slate-400 truncate">
                  Pre-installed inside {space.name} · Separate Google Play instance
                </div>
              )}
            </div>
          </div>

          <div className="flex items-center gap-1.5 shrink-0">
            {!compact && (
              <button
                type="button"
                onClick={onOpenSideload}
                className="hidden sm:inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 dark:hover:bg-slate-800 whitespace-nowrap cursor-pointer"
              >
                <PackagePlus size={14} />
                <span>Sideload APK</span>
              </button>
            )}
            {compact && onExpandStore && (
              <button
                type="button"
                onClick={onExpandStore}
                title="Expand Play Store"
                aria-label="Expand Play Store"
                className="inline-flex h-8 w-8 items-center justify-center rounded-lg text-slate-500 hover:bg-slate-100 hover:text-slate-800 dark:text-slate-400 dark:hover:bg-slate-800 cursor-pointer"
              >
                <Maximize2 size={15} />
              </button>
            )}
            <button
              type="button"
              onClick={() => {
                setAccountInput(space.googleAccount || '');
                setAccountOpen((v) => !v);
              }}
              aria-label="Manage Play Store Google Account"
              className="inline-flex items-center gap-1.5 rounded-lg px-2 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100 dark:text-slate-200 dark:hover:bg-slate-800 cursor-pointer"
            >
              <UserCircle2 size={compact ? 18 : 19} className="text-[#057A55] dark:text-emerald-400" />
              {!compact && (
                <span className="max-w-[140px] truncate hidden md:inline">
                  {space.googleAccount || 'Sign in'}
                </span>
              )}
            </button>
          </div>
        </div>

        {/* Inline Google Account Switcher */}
        {accountOpen && (
          <form
            onSubmit={handleSaveAccount}
            className="mt-2.5 rounded-xl border border-slate-200 bg-slate-50 p-3 dark:border-slate-700 dark:bg-slate-900"
          >
            <div className="flex items-center justify-between">
              <span className="text-xs font-semibold text-slate-800 dark:text-slate-100">
                Space Play Store account
              </span>
              <button
                type="button"
                onClick={() => setAccountOpen(false)}
                className="text-slate-400 hover:text-slate-600 dark:hover:text-slate-200 cursor-pointer"
                aria-label="Close account editor"
              >
                <X size={14} />
              </button>
            </div>
            <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
              Independent from your host device and Work Profile accounts.
            </p>
            <div className="mt-2 flex items-center gap-2">
              <input
                type="email"
                value={accountInput}
                onChange={(e) => setAccountInput(e.target.value)}
                placeholder="second.account@gmail.com"
                className="min-w-0 flex-1 rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs text-slate-900 focus:border-[#057A55] focus:outline-none dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100"
              />
              <button
                type="submit"
                className="rounded-lg bg-[#057A55] px-3 py-1.5 text-xs font-medium text-white hover:bg-[#046C4E] whitespace-nowrap cursor-pointer"
              >
                Save
              </button>
            </div>
            {space.googleAccount && (
              <button
                type="button"
                onClick={() => {
                  onUpdateAccount(null);
                  setAccountOpen(false);
                }}
                className="mt-2 text-xs text-red-600 hover:underline dark:text-red-400 cursor-pointer"
              >
                Sign out from {space.name}
              </button>
            )}
          </form>
        )}

        {/* Search Input */}
        <div className="relative mt-2.5">
          <Search
            size={15}
            className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-400"
          />
          <input
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder={`Search apps & games for ${space.name}`}
            className={`w-full rounded-xl border border-slate-200 bg-slate-50 pl-9 pr-8 text-slate-900 placeholder:text-slate-400 focus:border-[#057A55] focus:bg-white focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100 dark:focus:bg-slate-950 ${
              compact ? 'py-2 text-xs' : 'py-2.5 text-sm'
            }`}
          />
          {query && (
            <button
              type="button"
              onClick={() => setQuery('')}
              aria-label="Clear search"
              className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600 cursor-pointer"
            >
              <X size={14} />
            </button>
          )}
        </div>

        {/* Interactive Store Tabs */}
        <div className="mt-2.5 flex items-center gap-1 rounded-lg bg-slate-100 p-1 dark:bg-slate-800/80">
          {(
            [
              { id: 'for-you', label: 'For you' },
              { id: 'charts', label: 'Top charts' },
              {
                id: 'installed',
                label: `In space (${space.installedApps.length})`,
              },
            ] as { id: StoreTab; label: string }[]
          ).map((t) => (
            <button
              key={t.id}
              type="button"
              onClick={() => setStoreTab(t.id)}
              className={`flex-1 rounded-md px-2.5 py-1.5 text-xs font-medium transition-colors whitespace-nowrap cursor-pointer ${
                storeTab === t.id
                  ? 'bg-white text-slate-900 shadow-xs dark:bg-[#161B22] dark:text-slate-100'
                  : 'text-slate-600 hover:text-slate-900 dark:text-slate-400 dark:hover:text-slate-200'
              }`}
            >
              {t.label}
            </button>
          ))}
        </div>
      </div>

      {/* Store Body */}
      <div className={`flex-1 overflow-y-auto clean-scroll ${compact ? 'p-3 space-y-4' : 'p-5 lg:p-8 space-y-6'}`}>
        {/* Hero Banner (shown on For You when not searching) */}
        {storeTab === 'for-you' && !query && selectedCategory === 'All' && (
          <div className="relative overflow-hidden rounded-2xl bg-[#0F2922]">
            {!bannerError && (
              <img
                src={STORE_HERO_BANNER}
                alt="Standalone virtual container showcase"
                referrerPolicy="no-referrer"
                onError={() => setBannerError(true)}
                className={`w-full object-cover ${compact ? 'h-28' : 'h-44 sm:h-52'}`}
              />
            )}
            <div className="absolute inset-0 bg-gradient-to-t from-black/85 via-black/45 to-black/15" />
            <div className={`absolute inset-x-0 bottom-0 ${compact ? 'p-3' : 'p-5 sm:p-6'}`}>
              <div className="text-xs font-medium text-emerald-300">
                Standalone Play Store · Not a Work Profile
              </div>
              <h3
                className={`font-display font-bold tracking-tight text-white mt-0.5 ${
                  compact ? 'text-sm leading-tight' : 'text-xl sm:text-2xl max-w-lg text-balance'
                }`}
              >
                Install separate apps into {space.name}
              </h3>
              {!compact && (
                <p className="mt-1 text-xs sm:text-sm text-slate-200/90 max-w-xl">
                  Every app installed here keeps its own account login, cache, and files inside this isolated container.
                </p>
              )}
            </div>
          </div>
        )}

        {/* Installed in Space Tab */}
        {storeTab === 'installed' ? (
          space.installedApps.length === 0 ? (
            <div className="flex flex-col items-center justify-center rounded-xl border border-dashed border-slate-300 py-10 px-4 text-center dark:border-slate-700">
              <PlayStoreMark size={32} />
              <p className="mt-3 text-sm font-semibold text-slate-800 dark:text-slate-100">
                No extra apps installed yet
              </p>
              <p className="mt-1 max-w-xs text-xs text-slate-500 dark:text-slate-400">
                Browse the Play Store catalog to install separate apps directly into {space.name}.
              </p>
              <button
                type="button"
                onClick={() => setStoreTab('for-you')}
                className="mt-4 rounded-lg bg-[#057A55] px-4 py-2 text-xs font-medium text-white hover:bg-[#046C4E] cursor-pointer"
              >
                Browse apps
              </button>
            </div>
          ) : (
            <div className="divide-y divide-slate-100 dark:divide-slate-800">
              {space.installedApps.map((app) => (
                <div
                  key={app.appId}
                  className="flex items-center justify-between gap-3 py-3"
                >
                  <button
                    type="button"
                    onClick={() => onOpenApp(app.appId)}
                    className="flex min-w-0 flex-1 items-center gap-3 text-left cursor-pointer"
                  >
                    <AppIcon
                      glyph={app.glyph}
                      bg={app.iconBg}
                      size={compact ? 'sm' : 'md'}
                    />
                    <div className="min-w-0">
                      <div className="truncate text-sm font-semibold text-slate-900 dark:text-slate-100">
                        {app.name}
                      </div>
                      <div className="truncate text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                        {app.source === 'sideload' ? 'Sideloaded APK' : 'Play Store'} ·{' '}
                        {formatStorage(app.sizeMB + app.dataMB + app.cacheMB)}
                      </div>
                    </div>
                  </button>
                  <div className="flex items-center gap-1.5 shrink-0">
                    <button
                      type="button"
                      onClick={() => onOpenApp(app.appId)}
                      className="rounded-lg bg-slate-100 px-3 py-1.5 text-xs font-medium text-slate-800 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-100 dark:hover:bg-slate-700 cursor-pointer"
                    >
                      Open
                    </button>
                    <button
                      type="button"
                      onClick={() => onUninstallApp(app.appId)}
                      title={`Uninstall ${app.name}`}
                      aria-label={`Uninstall ${app.name}`}
                      className="inline-flex h-8 w-8 items-center justify-center rounded-lg text-slate-400 hover:bg-red-50 hover:text-red-600 dark:hover:bg-red-950/50 dark:hover:text-red-400 cursor-pointer"
                    >
                      <Trash2 size={14} />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )
        ) : (
          <>
            {/* Category Filter Row */}
            <div className="flex items-center gap-1.5 overflow-x-auto pb-1 clean-scroll">
              {APP_CATEGORIES.map((cat) => {
                const active = selectedCategory === cat;
                return (
                  <button
                    key={cat}
                    type="button"
                    onClick={() => setSelectedCategory(cat)}
                    className={`rounded-lg px-3 py-1.5 text-xs font-medium transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                      active
                        ? 'bg-slate-900 text-white dark:bg-slate-100 dark:text-slate-900'
                        : 'bg-slate-100 text-slate-600 hover:bg-slate-200 hover:text-slate-900 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700'
                    }`}
                  >
                    {cat}
                  </button>
                );
              })}
            </div>

            {/* Featured Strip (expanded mode only) */}
            {!compact && storeTab === 'for-you' && !query && selectedCategory === 'All' && (
              <div>
                <h4 className="font-display text-sm font-semibold text-slate-900 dark:text-slate-100 mb-3">
                  Popular for separate spaces
                </h4>
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 xl:grid-cols-4">
                  {featuredApps.map((app) => {
                    const installed = installedMap.has(app.id);
                    const job = getJob(app.id);
                    return (
                      <div
                        key={app.id}
                        className="flex flex-col justify-between gap-3 rounded-xl border border-slate-200 bg-white p-4 transition-colors hover:border-slate-300 dark:border-slate-800 dark:bg-slate-900/50 dark:hover:border-slate-700"
                      >
                        <button
                          type="button"
                          onClick={() => setDetailApp(app)}
                          className="flex items-start gap-3 text-left cursor-pointer"
                        >
                          <AppIcon glyph={app.glyph} bg={app.iconBg} size="md" />
                          <div className="min-w-0">
                            <div className="truncate text-sm font-semibold text-slate-900 dark:text-slate-100">
                              {app.name}
                            </div>
                            <div className="mt-0.5 text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                              {app.category} · {app.sizeMB} MB
                            </div>
                            <div className="mt-0.5 text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                              {app.rating.toFixed(1)} rating · {app.downloads}
                            </div>
                          </div>
                        </button>
                        <InstallActionButton
                          installed={installed}
                          job={job}
                          onInstall={() => onInstallApp(app)}
                          onOpen={() => onOpenApp(app.id)}
                          fullWidth
                        />
                      </div>
                    );
                  })}
                </div>
              </div>
            )}

            {/* Main Catalog List / Grid */}
            <div>
              <div className="mb-2 flex items-center justify-between">
                <h4 className="font-display text-sm font-semibold text-slate-900 dark:text-slate-100">
                  {storeTab === 'charts' ? 'Top rated apps' : 'Catalog'}
                </h4>
                <span className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                  {filteredCatalog.length} apps
                </span>
              </div>

              {filteredCatalog.length === 0 ? (
                <div className="py-10 text-center text-sm text-slate-500 dark:text-slate-400">
                  No apps match &ldquo;{query}&rdquo;.
                </div>
              ) : compact ? (
                <div className="divide-y divide-slate-100 dark:divide-slate-800">
                  {filteredCatalog.map((app) => (
                    <div
                      key={app.id}
                      className="flex items-center justify-between gap-2.5 py-2.5"
                    >
                      <button
                        type="button"
                        onClick={() => setDetailApp(app)}
                        className="flex min-w-0 flex-1 items-center gap-2.5 text-left cursor-pointer"
                      >
                        <AppIcon glyph={app.glyph} bg={app.iconBg} size="sm" />
                        <div className="min-w-0">
                          <div className="truncate text-[13px] font-semibold text-slate-900 dark:text-slate-100">
                            {app.name}
                          </div>
                          <div className="truncate text-[11px] text-slate-500 dark:text-slate-400 tabular-nums">
                            {app.category} · {app.sizeMB} MB · {app.rating.toFixed(1)}
                          </div>
                        </div>
                      </button>
                      <InstallActionButton
                        installed={installedMap.has(app.id)}
                        job={getJob(app.id)}
                        onInstall={() => onInstallApp(app)}
                        onOpen={() => onOpenApp(app.id)}
                      />
                    </div>
                  ))}
                </div>
              ) : (
                <div className="grid grid-cols-1 gap-x-8 divide-y divide-slate-100 md:grid-cols-2 dark:divide-slate-800">
                  {filteredCatalog.map((app) => (
                    <div
                      key={app.id}
                      className="flex items-center justify-between gap-3 py-3.5"
                    >
                      <button
                        type="button"
                        onClick={() => setDetailApp(app)}
                        className="flex min-w-0 flex-1 items-center gap-3.5 text-left cursor-pointer"
                      >
                        <AppIcon glyph={app.glyph} bg={app.iconBg} size="md" />
                        <div className="min-w-0">
                          <div className="truncate text-sm font-semibold text-slate-900 dark:text-slate-100">
                            {app.name}
                          </div>
                          <div className="truncate text-xs text-slate-500 dark:text-slate-400">
                            {app.developer}
                          </div>
                          <div className="mt-0.5 text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                            {app.category} · {app.sizeMB} MB · {app.rating.toFixed(1)} ★
                          </div>
                        </div>
                      </button>
                      <InstallActionButton
                        installed={installedMap.has(app.id)}
                        job={getJob(app.id)}
                        onInstall={() => onInstallApp(app)}
                        onOpen={() => onOpenApp(app.id)}
                      />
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

function InstallActionButton({
  installed,
  job,
  onInstall,
  onOpen,
  fullWidth = false,
}: {
  installed: boolean;
  job?: InstallJob;
  onInstall: () => void;
  onOpen: () => void;
  fullWidth?: boolean;
}) {
  if (job) {
    return (
      <div
        className={`flex flex-col items-end justify-center gap-1 shrink-0 ${
          fullWidth ? 'w-full' : 'w-[78px]'
        }`}
      >
        <div className="flex w-full items-center justify-between text-[10px] font-medium text-[#057A55] dark:text-emerald-400 tabular-nums">
          <span className="capitalize">{job.phase === 'downloading' ? 'Getting' : job.phase}</span>
          <span>{job.progress}%</span>
        </div>
        <div className="h-1.5 w-full overflow-hidden rounded-full bg-slate-200 dark:bg-slate-700">
          <div
            className="h-full bg-[#057A55] transition-all duration-150"
            style={{ width: `${job.progress}%` }}
          />
        </div>
      </div>
    );
  }

  if (installed) {
    return (
      <button
        type="button"
        onClick={onOpen}
        className={`inline-flex items-center justify-center gap-1 rounded-lg bg-slate-100 px-3 py-1.5 text-xs font-semibold text-slate-800 transition-colors hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-100 dark:hover:bg-slate-700 whitespace-nowrap shrink-0 cursor-pointer ${
          fullWidth ? 'w-full' : ''
        }`}
      >
        <Check size={12} className="text-[#057A55] dark:text-emerald-400" />
        <span>Open</span>
      </button>
    );
  }

  return (
    <button
      type="button"
      onClick={onInstall}
      className={`inline-flex items-center justify-center rounded-lg bg-[#057A55] px-3.5 py-1.5 text-xs font-semibold text-white transition-colors hover:bg-[#046C4E] whitespace-nowrap shrink-0 cursor-pointer ${
        fullWidth ? 'w-full' : ''
      }`}
    >
      Install
    </button>
  );
}
