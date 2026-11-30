import React from 'react';
import { useAppStore } from '../stores/appStore';
import { useAccountStore } from '../stores/appStore';
import { ChevronLeft, ChevronRight, Minimize, Maximize, X, Monitor } from 'lucide-react';
import { getCurrentWindow } from '@tauri-apps/api/window';
import { isTauri } from '@tauri-apps/api/core';
import type { TabId } from '../types/index';

const tabLabels: Record<TabId, string> = {
  play: 'Play',
  profiles: 'Profiles',
  mods: 'Mods',
  textures: 'Textures',
  skins: 'Skins',
  servers: 'Servers',
  news: 'News',
  settings: 'Settings',
  accounts: 'Profiles / Accounts',
  about: 'About',
};

export function TopBar() {
  const { addLog, isLaunching, activeTab, navigationHistory, navigationIndex, goBack, goForward } = useAppStore();
  const { accounts, activeAccountId } = useAccountStore();
  const [isOnline, setIsOnline] = React.useState(navigator.onLine);
  const [isMaximized, setIsMaximized] = React.useState(false);
  // [FIXED] Use Tauri's window API instead of unregistered invoke commands.
  const currentWindow = isTauri() ? getCurrentWindow() : null;
  const activeAccount = accounts.find((account) => account.id === activeAccountId);
  const statusLabel = !isOnline
    ? 'Offline'
    : !activeAccount
      ? 'Online'
      : activeAccount.type === 'offline'
        ? 'Local profile'
        : activeAccount.accessToken && (!activeAccount.expiresAt || activeAccount.expiresAt > Date.now())
          ? 'Authenticated'
          : 'Sign-in required';

  React.useEffect(() => {
    if (!currentWindow) return;
    let unlistenResize: (() => void) | undefined;
    void currentWindow.isMaximized()
      .then(setIsMaximized)
      .catch((error) => addLog({ level: 'error', message: 'Failed to read window state', context: { error } }));
    void currentWindow.onResized(() => {
      void currentWindow.isMaximized()
        .then(setIsMaximized)
        .catch((error) => addLog({ level: 'error', message: 'Failed to read window state', context: { error } }));
    }).then((unlisten) => {
      unlistenResize = unlisten;
    }).catch((error) => addLog({ level: 'error', message: 'Failed to subscribe to window resize', context: { error } }));
    return () => unlistenResize?.();
  }, []);

  React.useEffect(() => {
    const handleOnline = () => setIsOnline(true);
    const handleOffline = () => setIsOnline(false);
    window.addEventListener('online', handleOnline);
    window.addEventListener('offline', handleOffline);
    return () => {
      window.removeEventListener('online', handleOnline);
      window.removeEventListener('offline', handleOffline);
    };
  }, []);

  const handleMinimize = async () => {
    if (!currentWindow) return;
    try {
      await currentWindow.minimize();
    } catch (error) {
      addLog({ level: 'error', message: 'Failed to minimize window', context: { error } });
    }
  };

  const handleMaximize = async () => {
    if (!currentWindow) return;
    try {
      await currentWindow.toggleMaximize();
      setIsMaximized(await currentWindow.isMaximized());
    } catch (error) {
      addLog({ level: 'error', message: 'Failed to maximize window', context: { error } });
    }
  };

  const handleClose = async () => {
    if (!currentWindow) return;
    try {
      await currentWindow.close();
    } catch (error) {
      addLog({ level: 'error', message: 'Failed to close window', context: { error } });
    }
  };

  return (
    <header
      className="drag-region flex h-12 items-center justify-between gap-4 border-b border-border bg-surface px-4"
      role="banner"
    >
      <div className="drag-region no-drag flex min-w-0 flex-1 items-center gap-1">
        <button
          type="button"
          onClick={goBack}
          disabled={navigationIndex <= 0}
          className="btn-icon h-8 w-8 p-1"
          aria-label="Go back"
          title="Go back"
        >
          <ChevronLeft className="h-4 w-4" />
        </button>
        <button
          type="button"
          onClick={goForward}
          disabled={navigationIndex >= navigationHistory.length - 1}
          className="btn-icon h-8 w-8 p-1"
          aria-label="Go forward"
          title="Go forward"
        >
          <ChevronRight className="h-4 w-4" />
        </button>
        <nav className="ml-2 flex min-w-0 items-center gap-2 text-caption" aria-label="Breadcrumb">
          <span className="truncate text-text-subtle">HTR Launcher</span>
          <ChevronRight className="h-3.5 w-3.5 shrink-0 text-text-subtle" aria-hidden="true" />
          <span className="truncate font-medium text-text" aria-current="page">{tabLabels[activeTab]}</span>
        </nav>
      </div>

      <div className="drag-region no-drag flex items-center gap-2">
        <div className="flex items-center gap-1.5">
          <span
            className={`flex h-2 w-2 rounded-full ${isOnline ? 'bg-success' : 'bg-danger'}`}
            aria-hidden="true"
          />
          <span className="text-caption text-text-muted" title={statusLabel}>
            {statusLabel}
          </span>
        </div>

        {isLaunching && (
          <div className="flex items-center gap-1.5 rounded-md bg-primary-muted px-2 py-1 text-primary" role="status" aria-live="polite">
            <div className="h-3.5 w-3.5 animate-spin-slow border-2 border-primary border-t-transparent rounded-full" />
            <span className="text-caption">Launching…</span>
          </div>
        )}
      </div>

      {currentWindow && <div className="drag-region no-drag flex items-center gap-1">
        <button
          type="button"
          onClick={handleMinimize}
          className="btn-icon drag-region no-drag"
          aria-label="Minimize"
        >
          <Minimize className="h-4 w-4" />
        </button>
        <button
          type="button"
          onClick={handleMaximize}
          className="btn-icon drag-region no-drag"
          aria-label={isMaximized ? 'Restore' : 'Maximize'}
        >
          {isMaximized ? <Monitor className="h-4 w-4" /> : <Maximize className="h-4 w-4" />}
        </button>
        <button
          type="button"
          onClick={handleClose}
          className="btn-icon drag-region no-drag hover:text-danger"
          aria-label="Close"
        >
          <X className="h-4 w-4" />
        </button>
      </div>}
    </header>
  );
}