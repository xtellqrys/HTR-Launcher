import { useEffect, useState } from 'react';
import { useAccountStore, useAppStore } from '../stores/appStore';
import { Play, SquareUser, Settings, Image, Info, ChevronLeft, ChevronRight, Puzzle, Shirt, Newspaper, CircleUserRound, Compass } from 'lucide-react';
import type { TabId } from '../types';

const primaryTabs: Array<{ id: TabId; label: string; icon: typeof Play }> = [
  { id: 'play', label: 'Play', icon: Play },
  { id: 'profiles', label: 'Profiles', icon: SquareUser },
];
const libraryTabs: Array<{ id: TabId; label: string; icon: typeof Play }> = [
  { id: 'mods', label: 'Mods', icon: Puzzle },
  { id: 'find-mods', label: 'Find Mods', icon: Compass },
  { id: 'textures', label: 'Textures', icon: Image },
  { id: 'skins', label: 'Skins', icon: Shirt },
];
const utilityTabs: Array<{ id: TabId; label: string; icon: typeof Play }> = [
  { id: 'news', label: 'News', icon: Newspaper },
  { id: 'settings', label: 'Settings', icon: Settings },
  { id: 'about', label: 'About', icon: Info },
];

const COLLAPSE_BREAKPOINT = 900;

export function Sidebar() {
  const { activeTab, setActiveTab, isSidebarCollapsed, toggleSidebar } = useAppStore();
  const { accounts, activeAccountId } = useAccountStore();
  const [isNarrow, setIsNarrow] = useState(() => window.innerWidth <= COLLAPSE_BREAKPOINT);

  useEffect(() => {
    const onResize = () => {
      setIsNarrow(window.innerWidth <= COLLAPSE_BREAKPOINT);
    };
    onResize();
    window.addEventListener('resize', onResize);
    return () => window.removeEventListener('resize', onResize);
  }, []);
  const collapsed = isSidebarCollapsed || isNarrow;
  const activeAccount = accounts.find((account) => account.id === activeAccountId);

  const renderTab = ({ id, label, icon: Icon }: { id: TabId; label: string; icon: typeof Play }) => {
    const selected = id === 'profiles'
      ? activeTab === 'profiles' || activeTab === 'accounts'
      : activeTab === id;
    return (
      <button
        key={id}
        onClick={() => setActiveTab(id)}
        className={`w-full ${collapsed ? 'justify-center px-0' : ''} ${
          selected ? 'sidebar-item-active' : 'sidebar-item'
        }`}
        aria-current={selected ? 'page' : undefined}
        aria-label={label}
        title={collapsed ? label : undefined}
      >
        <Icon className="h-5 w-5 shrink-0" aria-hidden="true" />
        {!collapsed && <span className="truncate">{label}</span>}
      </button>
    );
  };

  return (
    <aside
      className={`launcher-sidebar flex shrink-0 flex-col transition-all duration-normal glass-surface ${
        collapsed ? 'w-[72px]' : 'w-64'
      }`}
    >
      <div className={`flex h-16 items-center border-b border-border ${
        collapsed ? 'justify-center gap-1 px-1' : 'justify-between px-4'
      }`}>
        <div className="flex items-center gap-3">
          <img
            src="/htr-launcher-logo.jpg"
            alt=""
            aria-hidden="true"
            className={`${collapsed ? 'h-8 w-8' : 'h-10 w-10'} rounded-md object-cover`}
          />
          {!collapsed && <span className="font-semibold text-title">HTR Launcher</span>}
        </div>
        <button
          onClick={toggleSidebar}
          className={`btn-icon shrink-0 ${collapsed ? 'h-6 w-6 p-1' : '-ml-1'} ${isNarrow ? 'hidden' : ''}`}
          aria-label={isSidebarCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          aria-expanded={!isSidebarCollapsed}
          title={isSidebarCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
        >
          {isSidebarCollapsed ? <ChevronRight className="h-4 w-4" /> : <ChevronLeft className="h-5 w-5" />}
        </button>
      </div>

      <nav className="flex-1 overflow-y-auto space-y-4 px-2 py-4" aria-label="Main navigation">
        <div className="space-y-1">{primaryTabs.map(renderTab)}</div>
        <div className="space-y-1">
          {!collapsed && <p className="px-3 pb-1 text-small font-semibold uppercase tracking-wide text-text-subtle">Library</p>}
          {libraryTabs.map(renderTab)}
        </div>
        <div className="space-y-1">
          {!collapsed && <p className="px-3 pb-1 text-small font-semibold uppercase tracking-wide text-text-subtle">Discover</p>}
          {renderTab({ id: 'news', label: 'News', icon: Newspaper })}
        </div>
      </nav>

      <div className="border-t border-border px-2 py-3">
        <button
          type="button"
          onClick={() => setActiveTab('accounts')}
          className={`mb-2 flex w-full items-center gap-2 rounded-md p-2 text-left hover:bg-surface-elevated ${
            collapsed ? 'justify-center' : ''
          } ${activeTab === 'accounts' ? 'bg-primary-muted' : ''}`}
          aria-label={`Manage accounts${activeAccount ? `: ${activeAccount.username}` : ''}`}
          title={activeAccount ? `${activeAccount.username} · Manage accounts` : 'Manage accounts'}
          aria-current={activeTab === 'accounts' ? 'page' : undefined}
        >
          <CircleUserRound className="h-5 w-5 shrink-0 text-primary" aria-hidden="true" />
          {!collapsed && (
            <span className="min-w-0">
              <span className="block truncate text-caption font-medium text-text">{activeAccount?.username || 'No account selected'}</span>
              <span className="block text-small text-text-subtle">Account</span>
            </span>
          )}
        </button>
        <nav className="space-y-1" aria-label="Utility navigation">
          {utilityTabs.slice(1).map(renderTab)}
        </nav>
      </div>
    </aside>
  );
}