import { useAppStore } from '../stores/appStore';
import { Play, SquareUser, Settings, Image, Info, ChevronLeft, ChevronRight, Puzzle, Shirt, Server, Newspaper } from 'lucide-react';

const tabs = [
  { id: 'play', label: 'Play', icon: Play, section: 'main' },
  { id: 'profiles', label: 'Profiles', icon: SquareUser, section: 'main' },
  { id: 'mods', label: 'Mods', icon: Puzzle, section: 'main' },
  { id: 'textures', label: 'Textures', icon: Image, section: 'main' },
  { id: 'skins', label: 'Skins', icon: Shirt, section: 'main' },
  { id: 'servers', label: 'Servers', icon: Server, section: 'main' },
  { id: 'news', label: 'News', icon: Newspaper, section: 'main' },
  { id: 'settings', label: 'Settings', icon: Settings, section: 'utility' },
  { id: 'about', label: 'About', icon: Info, section: 'utility' },
] as const;

export function Sidebar() {
  const { activeTab, setActiveTab, isSidebarCollapsed, toggleSidebar } = useAppStore();

  return (
    <aside
      className={`flex flex-col transition-all duration-normal bg-surface border-r border-border ${
        isSidebarCollapsed ? 'w-[72px]' : 'w-64'
      }`}
    >
      <div className={`flex h-16 items-center border-b border-border ${
        isSidebarCollapsed ? 'justify-center gap-1 px-1' : 'justify-between px-4'
      }`}>
        <div className="flex items-center gap-3">
          <img
            src="/htr-launcher-logo.svg"
            alt=""
            aria-hidden="true"
            className={`${isSidebarCollapsed ? 'h-8 w-8' : 'h-10 w-10'} rounded-lg`}
          />
          {!isSidebarCollapsed && <span className="font-semibold text-title">HTR Launcher</span>}
        </div>
        <button
          onClick={toggleSidebar}
          className={`btn-icon shrink-0 ${isSidebarCollapsed ? 'h-6 w-6 p-1' : '-ml-1'}`}
          aria-label={isSidebarCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          aria-expanded={!isSidebarCollapsed}
          title={isSidebarCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
        >
          {isSidebarCollapsed ? <ChevronRight className="h-4 w-4" /> : <ChevronLeft className="h-5 w-5" />}
        </button>
      </div>

      <nav className="flex-1 overflow-y-auto px-2 py-4 space-y-1" aria-label="Main navigation">
        {tabs.filter(({ section }) => section === 'main').map(({ id, label, icon: Icon }) => {
          const selected = id === 'profiles'
            ? activeTab === 'profiles' || activeTab === 'accounts'
            : activeTab === id;
          return (
            <button
              key={id}
              onClick={() => setActiveTab(id)}
              className={`w-full ${isSidebarCollapsed ? 'justify-center px-0' : ''} ${
                selected ? 'sidebar-item-active' : 'sidebar-item'
              }`}
              aria-current={selected ? 'page' : undefined}
              aria-label={label}
              title={isSidebarCollapsed ? label : undefined}
            >
              <Icon className="h-5 w-5 flex-shrink-0" aria-hidden="true" />
              {!isSidebarCollapsed && <span className="truncate">{label}</span>}
            </button>
          );
        })}
      </nav>

      <nav className="space-y-1 border-t border-border px-2 py-3" aria-label="Utility navigation">
        {tabs.filter(({ section }) => section === 'utility').map(({ id, label, icon: Icon }) => {
          const selected = activeTab === id;
          return (
            <button
              key={id}
              onClick={() => setActiveTab(id)}
              className={`w-full ${isSidebarCollapsed ? 'justify-center px-0' : ''} ${
                selected ? 'sidebar-item-active' : 'sidebar-item'
              }`}
              aria-current={selected ? 'page' : undefined}
              aria-label={label}
              title={isSidebarCollapsed ? label : undefined}
            >
              <Icon className="h-5 w-5 flex-shrink-0" aria-hidden="true" />
              {!isSidebarCollapsed && <span className="truncate">{label}</span>}
            </button>
          );
        })}
      </nav>
    </aside>
  );
}