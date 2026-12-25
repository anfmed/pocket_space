import { Plus } from 'lucide-react';
import { WorkspaceTab } from '../types';

interface TopBarProps {
  activeTab: WorkspaceTab;
  onSelectTab: (tab: WorkspaceTab) => void;
  onCreateSpace: () => void;
}

const NAV_ITEMS: { id: WorkspaceTab; label: string }[] = [
  { id: 'workspace', label: 'Workspace' },
  { id: 'store', label: 'Play Store' },
  { id: 'apps', label: 'Installed Apps' },
  { id: 'isolation', label: 'Isolation' },
];

export function TopBar({ activeTab, onSelectTab, onCreateSpace }: TopBarProps) {
  return (
    <header className="sticky top-0 z-30 h-15 border-b border-slate-200/90 bg-white/95 backdrop-blur-md dark:border-slate-800 dark:bg-[#161B22]/95">
      <div className="mx-auto flex h-full max-w-[1440px] items-center justify-between gap-8 px-4 sm:px-6 lg:px-8">
        {/* Zone 1: Single-line brand wordmark */}
        <button
          type="button"
          onClick={() => onSelectTab('workspace')}
          className="font-display text-lg font-bold tracking-tight text-slate-900 transition-opacity hover:opacity-80 focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-[#057A55] dark:text-slate-100 whitespace-nowrap shrink-0 cursor-pointer"
        >
          PocketSpace
        </button>

        {/* Zone 2: 4 clean single-line navigation links */}
        <nav
          aria-label="Primary navigation"
          className="hidden md:flex items-center gap-7"
        >
          {NAV_ITEMS.map((item) => {
            const active = activeTab === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => onSelectTab(item.id)}
                className={`relative py-1.5 text-sm font-medium transition-colors whitespace-nowrap shrink-0 cursor-pointer focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-[#057A55] ${
                  active
                    ? 'text-[#057A55] dark:text-emerald-400'
                    : 'text-slate-600 hover:text-slate-900 dark:text-slate-400 dark:hover:text-slate-100'
                }`}
              >
                {item.label}
                {active && (
                  <span className="absolute inset-x-0 -bottom-[17px] h-[2px] bg-[#057A55] dark:bg-emerald-400" />
                )}
              </button>
            );
          })}
        </nav>

        {/* Zone 3: Single primary action */}
        <div className="flex items-center shrink-0">
          <button
            type="button"
            onClick={onCreateSpace}
            className="inline-flex items-center gap-1.5 rounded-lg bg-[#057A55] px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-[#046C4E] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#057A55] whitespace-nowrap shrink-0 cursor-pointer"
          >
            <Plus size={16} strokeWidth={2.2} />
            <span>New Space</span>
          </button>
        </div>
      </div>
    </header>
  );
}
