import React, { useRef, useState } from 'react';
import { useAppStore, useSpotifyPreferencesStore } from '../stores/appStore';
import { useAccountStore } from '../stores/appStore';
import { useVersionStore } from '../stores/appStore';
import { useProfileStore } from '../stores/appStore';
import { useTexturePackStore } from '../stores/appStore';
import { useMusicStore } from '../stores/appStore';
import { Play, User, Box as Cube, Loader2, AlertCircle, CheckCircle, Plus, ChevronDown, Image, FolderOpen, RefreshCw, Search, Settings as SettingsIcon, X } from 'lucide-react';
import { isTauri } from '@tauri-apps/api/core';
import { listen } from '@tauri-apps/api/event';
import { getCurrentWindow } from '@tauri-apps/api/window';
import { SkinPreview } from '../components/SkinPreview';
import { LauncherNews } from '../components/LauncherNews';
import { getPerformanceJvmArgs } from '../lib/performance';
import { createHtrThemeConfig } from '../lib/themes';
import {
  authenticateOffline,
  authenticateMicrosoft,
  cancelGameLaunch,
  getMinecraftDirectory,
  getMediaGameBridge,
  getSpotifyAccount,
  getSpotifyGameBridge,
  launchGame,
  listLocalVersions,
  openVersionsFolder,
  detectJava,
  prepareMinecraftVersion,
  showMessage,
} from '../tauri-commands';

const FEATURED_VERSION_ID = '1.21.11';

function getGreeting(hour = new Date().getHours()) {
  if (hour < 5) return 'Good night';
  if (hour < 12) return 'Good morning';
  if (hour < 17) return 'Good afternoon';
  if (hour < 21) return 'Good evening';
  return 'Good night';
}

export function PlayScreen() {
  const {
    settings,
    addLog,
    isLaunching,
    setIsLaunching,
    launchProgress,
    setLaunchProgress,
    requestLaunchCancel,
    clearLaunchCancelRequest,
    requestAddAccountDialog,
    setActiveTab,
    pendingServer,
    clearPendingServer,
    logs,
    setLaunchLogExpanded,
  } = useAppStore();
  const { accounts, activeAccountId, addAccount, setActiveAccount, refreshAccount: refreshAccountStore } = useAccountStore();
  const { versions, manifest, selectedVersionId, setSelectedVersion, fetchVersions, filter, setFilter, search, setSearch, isLoading: versionsLoading } = useVersionStore();
  const { profiles, activeProfileId, createProfile, updateProfile, setActiveProfile } = useProfileStore();
  const { packs } = useTexturePackStore();

  const activeProfile = profiles.find(p => p.id === activeProfileId);
  // A profile-level account selection takes precedence over the global selection.
  const activeAccount = accounts.find((account) => account.id === (activeProfile?.accountId || activeAccountId));
  const activeSkin = activeAccount?.profile?.skins[0];
  const selectedVersion = versions.find(v => v.id === selectedVersionId);
  const enabledPacks = packs.filter(p => p.isEnabled && p.isValid);
  const playerName = activeAccount?.profile?.name || activeAccount?.username || 'there';
  const accountIsOnline = Boolean(
    activeAccount &&
    activeAccount.type !== 'offline' &&
    activeAccount.accessToken &&
    (!activeAccount.expiresAt || activeAccount.expiresAt > Date.now()) &&
    navigator.onLine
  );
  const loaderMatch = selectedVersionId?.match(/^(fabric|forge|quilt|neoforge)-loader-[^-]+-(.+)$/);
  const versionSummary = selectedVersionId
    ? loaderMatch
      ? `${loaderMatch[2]} with ${loaderMatch[1][0].toUpperCase()}${loaderMatch[1].slice(1)}`
      : `Minecraft ${selectedVersionId}`
    : 'Select a version below';

  const [showAccountMenu, setShowAccountMenu] = useState(false);
  const [showVersionMenu, setShowVersionMenu] = useState(false);
  const [showProfileMenu, setShowProfileMenu] = useState(false);
  const [isPreparingVersion, setIsPreparingVersion] = useState(false);
  const [isAuthenticatingMicrosoft, setIsAuthenticatingMicrosoft] = useState(false);
  const [localVersions, setLocalVersions] = useState<string[]>([]);
  const [isLoadingLocalVersions, setIsLoadingLocalVersions] = useState(false);
  const [offlineUsername, setOfflineUsername] = useState('');
  const [launchError, setLaunchError] = useState<string | null>(null);
  const accountSelectorRef = useRef<HTMLButtonElement>(null);
  const versionSelectorRef = useRef<HTMLButtonElement>(null);
  const profileSelectorRef = useRef<HTMLButtonElement>(null);

  React.useEffect(() => {
    if (!isTauri()) return;
    let active = true;
    let unlisten: (() => void) | undefined;
    void listen<{ stage: string; progress: number }>('htr-launch-progress', ({ payload }) => {
      if (!useAppStore.getState().launchCancelRequested) {
        setLaunchProgress(payload);
      }
    }).then((stopListening) => {
      if (active) unlisten = stopListening;
      else stopListening();
    }).catch((error: unknown) => {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not receive launch progress updates', context: { error: message } });
    });
    return () => {
      active = false;
      unlisten?.();
    };
  }, [addLog, setLaunchProgress]);

  const filteredVersions = versions
    .filter(v => {
      if (filter === 'release') return v.type === 'release';
      if (filter === 'snapshot') return v.type === 'snapshot';
      return true;
    })
    .filter(v => v.id.toLowerCase().includes(search.toLowerCase()));

  const canLaunch = !!activeAccount && !!selectedVersionId && !isPreparingVersion;

  const refreshLocalVersions = async () => {
    setIsLoadingLocalVersions(true);
    try {
      const gameDir = activeProfile?.gameDir || settings.game.gameDirectory || await getMinecraftDirectory();
      const discoveredVersions = await listLocalVersions(gameDir);
      setLocalVersions(discoveredVersions);
      return discoveredVersions;
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not load installed Minecraft versions', context: { error: message } });
      showMessage({ title: 'Could Not Load Installed Versions', message, kind: 'error' });
      return null;
    } finally {
      setIsLoadingLocalVersions(false);
    }
  };

  const handleToggleVersionMenu = () => {
    const shouldOpen = !showVersionMenu;
    setShowAccountMenu(false);
    setShowProfileMenu(false);
    setShowVersionMenu(shouldOpen);
    if (shouldOpen) {
      void refreshLocalVersions();
      if (versions.length === 0) void fetchVersions();
    }
  };

  const handleSelectVersion = (versionId: string) => {
    setSelectedVersion(versionId);
    if (activeProfile) updateProfile(activeProfile.id, { versionId });
    setLaunchError(null);
    closeSelectors(true);
  };

  const handleSelectAccount = (accountId: string) => {
    if (activeProfile?.accountId) {
      updateProfile(activeProfile.id, { accountId });
    } else {
      setActiveAccount(accountId);
    }
    setLaunchError(null);
    closeSelectors(true);
  };

  const closeSelectors = (restoreFocus = false) => {
    const activeSelector = showAccountMenu
      ? accountSelectorRef
      : showVersionMenu
        ? versionSelectorRef
        : showProfileMenu
          ? profileSelectorRef
          : null;
    setShowAccountMenu(false);
    setShowVersionMenu(false);
    setShowProfileMenu(false);
    if (restoreFocus && activeSelector?.current) {
      requestAnimationFrame(() => activeSelector.current?.focus());
    }
  };

  const handleSelectorKeyDown = (event: React.KeyboardEvent<HTMLDivElement>) => {
    if (event.key !== 'Escape') return;
    if (!showAccountMenu && !showVersionMenu && !showProfileMenu) return;
    event.preventDefault();
    closeSelectors(true);
  };

  const handleCancelLaunch = async () => {
    requestLaunchCancel();
    setLaunchProgress({ stage: 'Cancelling launch...', progress: launchProgress?.progress ?? 0 });
    try {
      await cancelGameLaunch();
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Failed to cancel game launch', context: { error: message } });
      showMessage({ title: 'Could Not Cancel Launch', message, kind: 'error' });
    }
  };

  const handleLaunch = async () => {
    const throwIfLaunchCancelled = () => {
      if (useAppStore.getState().launchCancelRequested) {
        throw new Error('Launch cancelled.');
      }
    };

    if (!activeAccount) {
      showMessage({ title: 'Account Required', message: 'Select or add a Minecraft account before launching.', kind: 'warning' });
      return;
    }
    if (!selectedVersionId) {
      showMessage({ title: 'Version Required', message: 'Select a Minecraft version before launching.', kind: 'warning' });
      return;
    }

    setIsLaunching(true);
    setLaunchError(null);
    clearLaunchCancelRequest();
    setLaunchProgress({ stage: 'Preparing your session...', progress: 0 });
    addLog({ level: 'info', message: 'Starting game launch', context: { account: activeAccount.username, version: selectedVersionId } });

    try {
      // [FIXED] Refresh expired or non-persisted Microsoft tokens before starting Java.
      let accountForLaunch = activeAccount;
      if (
        activeAccount.type === 'microsoft' &&
        (!activeAccount.accessToken || (activeAccount.expiresAt && activeAccount.expiresAt <= Date.now() + 60_000))
      ) {
        await refreshAccountStore(activeAccount.id);
        throwIfLaunchCancelled();
        const refreshedAccount = useAccountStore.getState().accounts.find((account) => account.id === activeAccount.id);
        if (!refreshedAccount?.accessToken) {
          throw new Error('Microsoft account refresh did not return a valid Minecraft access token. Sign in again.');
        }
        accountForLaunch = refreshedAccount;
      }

      const configuredGameDir = activeProfile?.gameDir || settings.game.gameDirectory;
      const gameDir = configuredGameDir || await getMinecraftDirectory();
      throwIfLaunchCancelled();
      const javaPath = settings.game.javaPath || (await detectJava())[0];
      throwIfLaunchCancelled();
      if (!javaPath) {
        throw new Error('Java was not found. Open Settings and use Detect Java to configure a runtime.');
      }
      const userJvmArgs = [
        ...(settings.game.customJvmArgs ? settings.game.customJvmArgs.split(' ').filter(Boolean) : []),
        ...(activeProfile?.javaArgs ? activeProfile.javaArgs.split(' ').filter(Boolean) : []),
      ];
      const jvmArgs = [
        ...userJvmArgs,
        ...getPerformanceJvmArgs(settings.game.performanceProfile, userJvmArgs),
      ];
      const memory = activeProfile?.memory || settings.game.defaultMemory;

      if (
        selectedVersionId.startsWith('fabric-loader-') &&
        selectedVersionId.endsWith('-1.21.11')
      ) {
        try {
          const bridge = await getMediaGameBridge(gameDir, selectedVersionId);
          throwIfLaunchCancelled();
          jvmArgs.push(
            `-Dtanslauncher.media.port=${bridge.port}`,
            `-Dtanslauncher.media.token=${bridge.token}`,
          );
        } catch (error) {
          throwIfLaunchCancelled();
          const mediaError = error instanceof Error ? error.message : String(error);
          addLog({
            level: 'warn',
            message: 'Windows media controls could not be prepared',
            context: { error: mediaError },
          });
          await showMessage({
            title: 'HTR Media Player HUD',
            message: `The game will launch without Windows media controls. ${mediaError}`,
            kind: 'warning',
          });
        }
      }

      const spotifyClientId = useSpotifyPreferencesStore.getState().clientId;
      if (spotifyClientId) {
        try {
          const spotifyAccount = await getSpotifyAccount(spotifyClientId);
          throwIfLaunchCancelled();
          if (
            spotifyAccount &&
            selectedVersionId.startsWith('fabric-loader-') &&
            selectedVersionId.endsWith('-1.21.11')
          ) {
            const bridge = await getSpotifyGameBridge(spotifyClientId, gameDir, selectedVersionId);
            throwIfLaunchCancelled();
            jvmArgs.push(
              `-Dtanslauncher.spotify.port=${bridge.port}`,
              `-Dtanslauncher.spotify.token=${bridge.token}`,
            );
          } else if (spotifyAccount) {
            addLog({
              level: 'warn',
              message: 'Spotify in-game controls skipped because the selected profile is not Fabric',
              context: { version: selectedVersionId },
            });
            await showMessage({
              title: 'Spotify In-Game Controls',
              message: 'Spotify will play normally, but the in-game controls need a Fabric Loader profile for Minecraft 1.21.11. Select or install that profile to use the overlay.',
              kind: 'warning',
            });
          }
        } catch (error) {
          const spotifyError = error instanceof Error ? error.message : String(error);
          addLog({
            level: 'warn',
            message: 'Spotify in-game controls could not be prepared',
            context: { error: spotifyError },
          });
          await showMessage({
            title: 'Spotify In-Game Controls',
            message: `The game will launch without the in-game Spotify overlay. ${spotifyError}`,
            kind: 'warning',
          });
        }
      }

      throwIfLaunchCancelled();
      const result = await launchGame({
        account: accountForLaunch,
        versionId: selectedVersionId,
        gameDir,
        profileName: activeProfile?.name || 'Default',
        javaPath,
        jvmArgs,
        memory,
        resourcePacks: enabledPacks.map(p => p.path),
        htrTheme: createHtrThemeConfig(settings.theme, settings.background),
        serverAddress: pendingServer?.address ?? null,
        serverPort: pendingServer?.port ?? null,
      });

      if (result.success) {
        clearPendingServer();
        clearLaunchCancelRequest();
        addLog({ level: 'info', message: 'Game launched successfully', context: { pid: result.pid } });
        setLaunchProgress({ stage: 'Game started!', progress: 100 });

        if (settings.music.autoPauseOnLaunch) {
          useMusicStore.getState().setPlaying(false);
        }

        setTimeout(() => {
          setIsLaunching(false);
          setLaunchProgress(null);
          if (settings.window.afterLaunch !== 'stay' && isTauri()) {
            const windowAction = settings.window.afterLaunch === 'tray'
              ? getCurrentWindow().hide()
              : getCurrentWindow().minimize();
            void windowAction.catch((error: unknown) => {
              const message = error instanceof Error ? error.message : String(error);
              addLog({ level: 'error', message: `Could not ${settings.window.afterLaunch === 'tray' ? 'hide' : 'minimize'} the launcher after game startup`, context: { error: message } });
            });
          }
        }, 450);
      } else {
        throw new Error(result.error || 'Launch failed');
      }
    } catch (error) {
      const message = error instanceof Error ? error.message : 'Launch failed';
      if (useAppStore.getState().launchCancelRequested || message.toLowerCase().includes('launch cancelled')) {
        addLog({ level: 'info', message: 'Game launch cancelled' });
      } else {
        setLaunchError(message);
        addLog({ level: 'error', message: 'Launch failed', context: { error: message } });
        showMessage({ title: 'Launch Failed', message, kind: 'error' });
      }
      clearLaunchCancelRequest();
      setIsLaunching(false);
      setLaunchProgress(null);
    }
  };

  const handleCopyFailureDiagnostics = async () => {
    const diagnostics = {
      application: 'HTR Launcher',
      capturedAt: new Date().toISOString(),
      platform: navigator.userAgent,
      error: launchError,
      recentLogs: logs.slice(-100).map(({ timestamp, level, message, context }) => ({
        timestamp: new Date(timestamp).toISOString(),
        level,
        message,
        context,
      })),
    };
    try {
      await navigator.clipboard.writeText(JSON.stringify(diagnostics, null, 2));
      addLog({ level: 'info', message: 'Launch diagnostics copied to clipboard' });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not copy launch diagnostics', context: { error: message } });
      await showMessage({ title: 'Copy Diagnostics Failed', message, kind: 'error' });
    }
  };

  const handleOpenVersionsFolder = async () => {
    try {
      const gameDir = activeProfile?.gameDir || settings.game.gameDirectory || await getMinecraftDirectory();
      await openVersionsFolder(gameDir);
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not open Minecraft versions folder', context: { error: message } });
      showMessage({ title: 'Could Not Open Versions Folder', message, kind: 'error' });
    }
  };

  const handleMicrosoftAuth = async () => {
    setIsAuthenticatingMicrosoft(true);
    try {
      const account = await authenticateMicrosoft();
      addAccount(account);
      setActiveAccount(account.id);
      if (activeProfile?.accountId) updateProfile(activeProfile.id, { accountId: account.id });
      closeSelectors(true);
      addLog({ level: 'info', message: `Signed in to Minecraft as ${account.username}` });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Microsoft sign-in failed', context: { error: message } });
      await showMessage({ title: 'Microsoft Sign-In Failed', message, kind: 'error' });
    } finally {
      setIsAuthenticatingMicrosoft(false);
    }
  };

  const handleOfflineAuth = async () => {
    if (!offlineUsername.trim()) return;
    try {
      const account = await authenticateOffline(offlineUsername.trim());
      addAccount(account);
      setActiveAccount(account.id);
      if (activeProfile?.accountId) updateProfile(activeProfile.id, { accountId: account.id });
      setOfflineUsername('');
      addLog({ level: 'info', message: `Signed in as ${account.username} (Offline)` });
    } catch (error) {
      const message = error instanceof Error ? error.message : 'Offline authentication failed';
      addLog({ level: 'error', message: 'Offline auth failed', context: { error: message } });
      showMessage({ title: 'Authentication Failed', message, kind: 'error' });
    }
    closeSelectors(true);
  };

  // [ADDED] Select the requested release only after Mojang metadata and game files validate.
  const handlePrepareFeaturedVersion = async () => {
    if (isPreparingVersion) return;
    setIsPreparingVersion(true);
    try {
      await fetchVersions();
      const versionState = useVersionStore.getState();
      if (versionState.error) throw new Error(versionState.error);
      if (!versionState.versions.some((version) => version.id === FEATURED_VERSION_ID)) {
        throw new Error(`Minecraft ${FEATURED_VERSION_ID} was not found in Mojang's official version manifest.`);
      }

      const gameDir = activeProfile?.gameDir || settings.game.gameDirectory || await getMinecraftDirectory();
      const clientJarDownloaded = await prepareMinecraftVersion(FEATURED_VERSION_ID, gameDir);
      setSelectedVersion(FEATURED_VERSION_ID);
      if (activeProfile) updateProfile(activeProfile.id, { versionId: FEATURED_VERSION_ID });
      closeSelectors(true);
      addLog({
        level: 'info',
        message: `Prepared Minecraft ${FEATURED_VERSION_ID}`,
        context: { gameDir, clientJarDownloaded },
      });
      showMessage({
        title: 'Version Ready',
        message: clientJarDownloaded
          ? `Minecraft ${FEATURED_VERSION_ID} and its required game files are prepared and selected.`
          : `The Minecraft ${FEATURED_VERSION_ID} client JAR was already present; required files are verified and the version is selected.`,
        kind: 'info',
      });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: `Could not prepare Minecraft ${FEATURED_VERSION_ID}`, context: { error: message } });
      showMessage({ title: 'Version Preparation Failed', message, kind: 'error' });
    } finally {
      setIsPreparingVersion(false);
    }
  };

  React.useEffect(() => {
    if (!isTauri()) return;
    if (versions.length === 0) {
      void fetchVersions().then(() => {
        const versionState = useVersionStore.getState();
        const profileState = useProfileStore.getState();
        const currentProfile = profileState.profiles.find((profile) => profile.id === profileState.activeProfileId);
        const fallbackVersion = versionState.manifest?.latest.release;
        const preferredVersion = currentProfile?.versionId && currentProfile.versionId !== 'latest-release'
          ? currentProfile.versionId
          : fallbackVersion;
        if (!versionState.selectedVersionId && preferredVersion) {
          versionState.setSelectedVersion(preferredVersion);
        }
      });
    } else if (!selectedVersionId && manifest?.latest.release) {
      setSelectedVersion(activeProfile?.versionId && activeProfile.versionId !== 'latest-release'
        ? activeProfile.versionId
        : manifest.latest.release);
    }
    // [FIXED] Re-read persisted state so React StrictMode's second effect pass cannot create a duplicate default profile.
    if (useProfileStore.getState().profiles.length === 0) {
      const profile = createProfile({
        name: 'Default',
        versionId: manifest?.latest.release || 'latest-release',
        gameDir: '',
        javaArgs: '',
        memory: settings.game.defaultMemory,
        resourcePacks: [],
        isDefault: true,
      });
      setActiveProfile(profile.id);
    }
  }, []);

  // [FIXED] Reflect profile changes made on the Profiles page when returning to Play.
  React.useEffect(() => {
    if (activeProfile?.versionId && activeProfile.versionId !== 'latest-release' && selectedVersionId !== activeProfile.versionId) {
      setSelectedVersion(activeProfile.versionId);
    }
  }, [activeProfile?.versionId]);

  return (
    <div className="max-w-6xl mx-auto space-y-5 animate-in" onKeyDown={handleSelectorKeyDown}>
      {isLaunching && launchProgress && (
        <div className="launch-experience-overlay" role="status" aria-live="polite">
          <div className="launch-experience-card">
            <div
              className={`launch-experience-ring ${launchProgress.stage === 'Game started!' ? 'launch-experience-ring--success' : ''}`}
              role="progressbar"
              aria-label="Minecraft launch progress"
              aria-valuemin={0}
              aria-valuemax={100}
              aria-valuenow={launchProgress.progress}
              aria-valuetext={`${launchProgress.stage}, ${launchProgress.progress}%`}
            >
              <svg viewBox="0 0 112 112" aria-hidden="true">
                <circle className="launch-ring-track" cx="56" cy="56" r="48" />
                <circle
                  className="launch-ring-value"
                  cx="56"
                  cy="56"
                  r="48"
                  style={{ strokeDashoffset: 301.59 * (1 - Math.min(100, Math.max(0, launchProgress.progress)) / 100) }}
                />
              </svg>
              {launchProgress.stage === 'Game started!' ? (
                <CheckCircle className="launch-ring-icon launch-ring-icon--success" aria-hidden="true" />
              ) : (
                <img src="/htr-launcher-logo.svg" alt="" className="launch-ring-logo" />
              )}
            </div>
            <p className="launch-experience-brand">HTR LAUNCHER</p>
            <h2 className="launch-experience-title">
              {launchProgress.stage === 'Game started!' ? 'You’re all set' : 'Getting your world ready'}
            </h2>
            <p key={launchProgress.stage} className="launch-experience-stage">{launchProgress.stage}</p>
            <span className="launch-experience-percent">{launchProgress.progress}%</span>
            {launchProgress.stage !== 'Game started!' && (
              <button
                type="button"
                onClick={() => void handleCancelLaunch()}
                disabled={launchProgress.stage === 'Cancelling launch...'}
                className="launch-experience-cancel"
              >
                {launchProgress.stage === 'Cancelling launch...' ? 'Cancelling…' : 'Cancel launch'}
              </button>
            )}
          </div>
        </div>
      )}
      <section className="relative isolate min-h-56 overflow-hidden rounded-xl border border-border bg-surface-elevated p-6 sm:p-8">
        <div
          className="pointer-events-none absolute inset-0 bg-[radial-gradient(ellipse_at_78%_22%,rgba(182,156,255,0.12),transparent_48%),linear-gradient(125deg,rgba(17,19,24,0.15),rgba(17,19,24,0.72))]"
          aria-hidden="true"
        />
        <div className="relative z-10 flex min-h-40 flex-col justify-between gap-6 sm:flex-row sm:items-center">
          <div className="min-w-0">
            <p className="text-small font-medium uppercase tracking-[0.12em] text-text-subtle">HTR Launcher</p>
            <h1 className="mt-3 text-2xl font-semibold leading-tight sm:text-3xl">
              {getGreeting()},{' '}
              <span className="inline-block max-w-[min(48vw,25rem)] truncate align-bottom" title={playerName}>
                {playerName}
              </span>
            </h1>
            <div className="mt-3 flex min-w-0 flex-wrap items-center gap-x-2 gap-y-1 text-caption text-text-muted">
              <span
                className={`h-2 w-2 rounded-full ${accountIsOnline ? 'bg-success' : 'bg-text-subtle'}`}
                aria-hidden="true"
              />
              <span>{activeAccount ? (accountIsOnline ? 'Online account' : 'Offline account') : 'No account selected'}</span>
              <span className="text-text-subtle" aria-hidden="true">·</span>
              <span className="max-w-full truncate">{versionSummary}</span>
              {activeProfile && (
                <>
                  <span className="text-text-subtle" aria-hidden="true">·</span>
                  <span className="max-w-40 truncate" title={activeProfile.name}>{activeProfile.name}</span>
                </>
              )}
            </div>
          </div>
          <div className="flex items-start gap-3 sm:items-center">
            <button
              type="button"
              onClick={() => setActiveTab('settings')}
              className="btn-secondary btn-icon h-12 w-12"
              aria-label="Open launch settings"
              title="Launch settings"
            >
              <SettingsIcon className="h-5 w-5" />
            </button>
            <div className="flex flex-col items-end gap-2">
              {pendingServer && (
                <div className="mb-2 flex max-w-[280px] items-center justify-between gap-3 rounded-md border border-primary/30 bg-primary/5 px-3 py-2 text-left">
                  <div className="min-w-0">
                    <p className="text-small font-medium">Joining {pendingServer.name}</p>
                    <p className="truncate font-mono text-caption text-text-muted">
                      {pendingServer.address}:{pendingServer.port}
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={clearPendingServer}
                    className="btn-ghost btn-icon h-8 w-8 shrink-0"
                    aria-label="Clear selected server"
                    title="Clear selected server"
                  >
                    <X className="h-4 w-4" />
                  </button>
                </div>
              )}
              <div className="flex items-center gap-2">
                <button
                  onClick={handleLaunch}
                  disabled={isLaunching || !canLaunch}
                  className={[
                    'btn-primary launch-button min-w-[152px] justify-center gap-2 py-3 text-body',
                    isLaunching ? 'launch-button--active' : '',
                    launchProgress?.stage === 'Game started!' ? 'launch-button--success' : '',
                  ].filter(Boolean).join(' ')}
                >
                  {launchProgress?.stage === 'Game started!' ? (
                    <CheckCircle className="h-5 w-5" />
                  ) : isLaunching || isPreparingVersion ? (
                    <Loader2 className="h-5 w-5 animate-spin" />
                  ) : (
                    <Play className="h-5 w-5" />
                  )}
                  <span>
                    {isPreparingVersion
                      ? 'Preparing version...'
                      : isLaunching
                        ? 'Launching...'
                        : pendingServer
                          ? 'Join Server'
                          : 'Play'}
                  </span>
                </button>
                {isLaunching && launchProgress?.stage !== 'Game started!' && (
                  <button
                    type="button"
                    onClick={() => void handleCancelLaunch()}
                    disabled={launchProgress?.stage === 'Cancelling launch...'}
                    className="btn-secondary btn-icon h-10 w-10 text-danger hover:bg-danger-muted"
                    aria-label="Cancel game launch"
                    title="Cancel game launch"
                  >
                    {launchProgress?.stage === 'Cancelling launch...'
                      ? <Loader2 className="h-5 w-5 animate-spin" />
                      : <X className="h-5 w-5" />}
                  </button>
                )}
              </div>
              {!canLaunch && (
                <div className="space-y-1 text-right text-text-subtle">
                  {!activeAccount && <p>Add an account to play</p>}
                  {!selectedVersionId && <p>Select a version to play</p>}
                  {isPreparingVersion && <p>Preparing the selected version…</p>}
                </div>
              )}
              {launchProgress && (
                <div className="launch-progress w-full max-w-[280px] space-y-2" role="status" aria-live="polite">
                  <div className="flex items-center justify-between text-small">
                    <span>{launchProgress.stage}</span>
                    <span>{launchProgress.progress}%</span>
                  </div>
                  <div
                    className="launch-progress-track h-2 overflow-hidden rounded-full"
                    role="progressbar"
                    aria-label="Game launch progress"
                    aria-valuemin={0}
                    aria-valuemax={100}
                    aria-valuenow={launchProgress.progress}
                  >
                    <div
                      className="launch-progress-fill h-full"
                      style={{ width: `${launchProgress.progress}%` }}
                    />
                  </div>
                </div>
              )}
              {launchError && (
                <div className="max-w-[420px] rounded-md border border-danger/50 bg-danger-muted p-3 text-left" role="alert">
                  <div className="flex items-start gap-3">
                    <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-danger" aria-hidden="true" />
                    <div className="min-w-0 flex-1">
                      <p className="font-medium text-text">Launch failed</p>
                      <p className="mt-1 break-words text-caption text-text-muted">{launchError}</p>
                    </div>
                  </div>
                  <div className="mt-3 flex flex-wrap gap-2">
                    <button type="button" className="btn-secondary px-3 py-1.5 text-caption" onClick={() => setLaunchLogExpanded(true)}>
                      View logs
                    </button>
                    <button type="button" className="btn-secondary px-3 py-1.5 text-caption" onClick={() => void handleCopyFailureDiagnostics()}>
                      Copy diagnostics
                    </button>
                    <button type="button" className="btn-secondary px-3 py-1.5 text-caption" onClick={() => void handleLaunch()}>
                      Retry
                    </button>
                  </div>
                </div>
              )}
            </div>
          </div>
        </div>
      </section>

      <div className="grid gap-5 xl:grid-cols-[minmax(0,1.65fr)_minmax(260px,0.8fr)]">
        <div className="space-y-4">
          <div className="grid gap-0 rounded-lg border border-border bg-surface md:grid-cols-3 md:divide-x md:divide-border">
            <div className="relative min-w-0 p-3">
              <div className="min-w-0">
            <h2 className="mb-2 text-caption font-medium text-text-muted">Account</h2>

            {showAccountMenu && (
              <div
                id="play-account-menu"
                role="region"
                aria-labelledby="play-account-selector"
                className="absolute left-0 top-full z-30 max-h-[calc(100vh-12rem)] w-[min(36rem,calc(100vw-20rem))] overflow-y-auto rounded-md border border-border-strong bg-surface p-4 shadow-elevated animate-in"
              >
                <div className="mb-3 flex items-center justify-between">
                  <h3 className="font-medium">Choose an account</h3>
                  <button type="button" className="btn-ghost btn-icon" onClick={() => closeSelectors()} aria-label="Close account selector">
                    <X className="h-4 w-4" />
                  </button>
                </div>
                <button
                  onClick={handleMicrosoftAuth}
                  disabled={isAuthenticatingMicrosoft}
                  className="btn-secondary w-full justify-center gap-3 py-3"
                >
                  <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-blue-600">
                    <svg className="h-5 w-5 text-white" viewBox="0 0 24 24" fill="currentColor">
                      <path d="M12 0C5.373 0 0 5.373 0 12s5.373 12 12 12 12-5.373 12-12S18.627 0 12 0zm5.521 17.34c-.24.359-.66.48-1.021.24-1.2-1.079-2.641-1.882-4.321-2.16-.361.599-.961.96-1.561.96-.839 0-1.501-.398-1.861-1.02l-.72-1.199c2.699-.72 4.801-2.639 5.641-5.339.06-.179-.06-.359-.24-.419-.181-.059-.36-.06-.541.06-1.32 2.159-3.841 3.779-6.721 3.779-4.08 0-7.2-2.939-7.2-7.201 0-.599.06-1.199.18-1.739.659-2.519 2.639-4.56 5.221-5.159.42-.06.72-.42.72-.9.001-1.321 1.321-3.12 4.021-3.12 1.02 0 1.92.119 2.701.359.061 4.68-3.419 8.58-7.621 9.659-.42.119-.72.479-.72.9 0 3.241 2.52 6.18 6.9 6.18 2.459 0 4.56-1.079 5.94-2.879.18.06.36.06.541-.06.179-.06.3-.24.359-.42zm-5.521-7.2c-2.16 0-4.14-1.379-4.74-3.299.72-2.579 3.06-4.56 5.64-4.56 1.799 0 3.36.78 4.501 2.1l-.72 1.2c-1.2-1.32-2.879-2.1-4.74-2.1-3.36 0-6.06 2.34-6.06 6.06 0 1.799.78 3.36 2.1 4.5zm0 0" />
                    </svg>
                  </div>
                  {isAuthenticatingMicrosoft && <Loader2 className="h-4 w-4 animate-spin" />}
                  <span>{isAuthenticatingMicrosoft ? 'Waiting for Microsoft sign-in...' : 'Sign in with Microsoft'}</span>
                </button>

                <div className="relative">
                  <div className="absolute inset-0 flex items-center">
                    <div className="w-full border-t border-border" />
                  </div>
                  <div className="relative flex justify-center text-caption text-text-subtle">
                    <span className="bg-surface px-2">or</span>
                  </div>
                </div>

                <div className="space-y-3">
                  <label htmlFor="offline-username" className="label">Offline Username</label>
                  <input
                    id="offline-username"
                    type="text"
                    value={offlineUsername}
                    onChange={(e) => setOfflineUsername(e.target.value)}
                    placeholder="Enter username for offline play"
                    className="input"
                    onKeyDown={(e) => e.key === 'Enter' && handleOfflineAuth()}
                  />
                  <button
                    onClick={handleOfflineAuth}
                    disabled={!offlineUsername.trim()}
                    className="btn-secondary w-full justify-center"
                  >
                    Play Offline
                  </button>
                </div>

                {accounts.length > 0 && (
                  <div className="pt-4 border-t border-border space-y-2">
                    <p className="text-caption text-text-muted">Signed in accounts:</p>
                    {accounts.map((account) => (
                      <button
                        key={account.id}
                        onClick={() => handleSelectAccount(account.id)}
                        className={`w-full flex items-center justify-between p-3 rounded-lg transition-colors ${
                          account.id === activeAccount?.id
                            ? 'bg-primary/10 border border-primary/30'
                            : 'hover:bg-surface-elevated'
                        }`}
                      >
                        <div className="flex items-center gap-3">
                          <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-primary/20 text-primary">
                            {account.type === 'microsoft' ? (
                              <svg className="h-5 w-5" viewBox="0 0 24 24" fill="currentColor">
                                <path d="M12 0C5.373 0 0 5.373 0 12s5.373 12 12 12 12-5.373 12-12S18.627 0 12 0zm5.521 17.34c-.24.359-.66.48-1.021.24-1.2-1.079-2.641-1.882-4.321-2.16-.361.599-.961.96-1.561.96-.839 0-1.501-.398-1.861-1.02l-.72-1.199c2.699-.72 4.801-2.639 5.641-5.339.06-.179-.06-.359-.24-.419-.181-.059-.36-.06-.541.06-1.32 2.159-3.841 3.779-6.721 3.779-4.08 0-7.2-2.939-7.2-7.201 0-.599.06-1.199.18-1.739.659-2.519 2.639-4.56 5.221-5.159.42-.06.72-.42.72-.9.001-1.321 1.321-3.12 4.021-3.12 1.02 0 1.92.119 2.701.359.061 4.68-3.419 8.58-7.621 9.659-.42.119-.72.479-.72.9 0 3.241 2.52 6.18 6.18 2.459 0 4.56-1.079 5.94-2.879.18.06.36.06.541-.06.179-.06.3-.24.359-.42zm-5.521-7.2c-2.16 0-4.14-1.379-4.74-3.299.72-2.579 3.06-4.56 5.64-4.56 1.799 0 3.36.78 4.501 2.1l-.72 1.2c-1.2-1.32-2.879-2.1-4.74-2.1-3.36 0-6.06 2.34-6.06 6.06 0 1.799.78 3.36 2.1 4.5zm0 0" />
                              </svg>
                            ) : (
                              <User className="h-5 w-5" />
                            )}
                          </div>
                          <div className="min-w-0">
                            <p className="truncate font-medium" title={account.username}>{account.username}</p>
                            <p className="text-caption text-text-muted capitalize">{account.type}</p>
                          </div>
                        </div>
                        {account.id === activeAccount?.id && <CheckCircle className="h-5 w-5 text-primary" />}
                      </button>
                    ))}
                  </div>
                )}
                <button
                  type="button"
                  className="btn-ghost w-full justify-start px-2"
                  onClick={() => {
                    closeSelectors();
                    setActiveTab('accounts');
                  }}
                >
                  Manage accounts
                </button>
              </div>
            )}

            <button
                type="button"
                id="play-account-selector"
                ref={accountSelectorRef}
                onClick={() => {
                  if (activeAccount) {
                    const shouldOpen = !showAccountMenu;
                    closeSelectors();
                    setShowAccountMenu(shouldOpen);
                  } else {
                    requestAddAccountDialog();
                    setActiveTab('accounts');
                  }
                }}
                aria-expanded={showAccountMenu}
                aria-controls="play-account-menu"
                aria-label={activeAccount ? `Manage account ${activeAccount.username}` : 'Add account'}
                className={`w-full text-left flex items-center gap-3 rounded-md px-3 py-2 transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                activeAccount ? 'bg-surface-elevated hover:bg-border' : 'border border-warning/40 bg-warning-muted'
              }`}>
                <div className="flex h-9 w-9 items-center justify-center rounded-md bg-primary-muted text-primary">
                  {activeAccount?.type === 'microsoft' ? (
                    <svg className="h-6 w-6" viewBox="0 0 24 24" fill="currentColor">
                      <path d="M12 0C5.373 0 0 5.373 0 12s5.373 12 12 12 12-5.373 12-12S18.627 0 12 0zm5.521 17.34c-.24.359-.66.48-1.021.24-1.2-1.079-2.641-1.882-4.321-2.16-.361.599-.961.96-1.561.96-.839 0-1.501-.398-1.861-1.02l-.72-1.199c2.699-.72 4.801-2.639 5.641-5.339.06-.179-.06-.359-.24-.419-.181-.059-.36-.06-.541.06-1.32 2.159-3.841 3.779-6.721 3.779-4.08 0-7.2-2.939-7.2-7.201 0-.599.06-1.199.18-1.739.659-2.519 2.639-4.56 5.221-5.159.42-.06.72-.42.72-.9.001-1.321 1.321-3.12 4.021-3.12 1.02 0 1.92.119 2.701.359.061 4.68-3.419 8.58-7.621 9.659-.42.119-.72.479-.72.9 0 3.241 2.52 6.18 6.18 2.459 0 4.56-1.079 5.94-2.879.18.06.36.06.541-.06.179-.06.3-.24.359-.42zm-5.521-7.2c-2.16 0-4.14-1.379-4.74-3.299.72-2.579 3.06-4.56 5.64-4.56 1.799 0 3.36.78 4.501 2.1l-.72 1.2c-1.2-1.32-2.879-2.1-4.74-2.1-3.36 0-6.06 2.34-6.06 6.06 0 1.799.78 3.36 2.1 4.5zm0 0" />
                    </svg>
                  ) : (
                    <User className="h-6 w-6" />
                  )}
                </div>
                <div className="flex-1 min-w-0">
                  <p className="font-medium truncate">{activeAccount?.username || 'No account selected'}</p>
                  <p className="text-caption text-text-muted capitalize">{activeAccount?.type || 'Click to add account'}</p>
                </div>
                {activeAccount && activeAccount.accessToken && activeAccount.expiresAt && activeAccount.expiresAt < Date.now() + 3600000 && (
                  <AlertCircle className="h-5 w-5 text-warning" aria-label="Token expiring soon" />
                )}
              </button>
          </div>

            </div>
          <div className="relative min-w-0 border-t border-border p-3 md:border-l md:border-t-0">
            <div className="min-w-0">
              <div className="min-w-0">
              <h2 className="mb-2 text-caption font-medium text-text-muted">Version</h2>

            {showVersionMenu && (
              <div
                id="play-version-menu"
                role="region"
                aria-labelledby="play-version-selector"
                className="absolute left-1/2 top-full z-30 max-h-[calc(100vh-12rem)] w-[min(36rem,calc(100vw-20rem))] -translate-x-1/2 overflow-y-auto rounded-md border border-border-strong bg-surface p-4 shadow-elevated animate-in"
              >
                <div className="mb-3 flex items-center justify-between">
                  <h3 className="font-medium">Choose a Minecraft version</h3>
                  <div className="flex items-center gap-1">
                    <button
                      type="button"
                      className="btn-ghost btn-icon"
                      onClick={() => void handleOpenVersionsFolder()}
                      aria-label="Open Minecraft versions folder"
                      title="Open Minecraft versions folder to add custom profiles"
                    >
                      <FolderOpen className="h-4 w-4" />
                    </button>
                    <button type="button" className="btn-ghost btn-icon" onClick={() => closeSelectors()} aria-label="Close version selector">
                      <X className="h-4 w-4" />
                    </button>
                  </div>
                </div>
                <div className="flex gap-2">
                  <div className="relative min-w-0 flex-1">
                    <Search className="pointer-events-none absolute left-3 top-1/2 h-5 w-5 -translate-y-1/2 text-primary" aria-hidden="true" />
                    <input
                      aria-label="Search Minecraft versions"
                      type="text"
                      value={search}
                      onChange={(e) => setSearch(e.target.value)}
                      placeholder="Search versions..."
                      className="input w-full pl-10"
                    />
                  </div>
                  <select
                    aria-label="Filter Minecraft versions"
                    value={filter}
                    onChange={(e) => setFilter(e.target.value as typeof filter)}
                    className="input w-auto"
                  >
                    <option value="all">All</option>
                    <option value="release">Releases</option>
                    <option value="snapshot">Snapshots</option>
                  </select>
                </div>

                <button
                  type="button"
                  onClick={() => void handlePrepareFeaturedVersion()}
                  disabled={isPreparingVersion}
                  aria-busy={isPreparingVersion}
                  className="w-full rounded-lg border border-primary/30 bg-primary/10 p-3 text-left transition-colors hover:bg-primary/15 disabled:opacity-60"
                >
                  <div className="flex items-center justify-between gap-3">
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="badge-primary">Official release</span>
                        <span className="font-mono text-body">Minecraft {FEATURED_VERSION_ID}</span>
                      </div>
                      <p className="mt-1 text-caption text-text-muted">
                        {isPreparingVersion ? 'Fetching Mojang metadata and verifying the client file…' : 'Select and prepare this version before playing'}
                      </p>
                    </div>
                    {isPreparingVersion
                      ? <Loader2 className="h-5 w-5 shrink-0 animate-spin text-primary" />
                      : selectedVersionId === FEATURED_VERSION_ID
                        ? <CheckCircle className="h-5 w-5 shrink-0 text-primary" />
                        : <span className="text-small text-primary">Select</span>}
                  </div>
                </button>

                {versionsLoading ? (
                  <div className="flex items-center justify-center py-8">
                    <Loader2 className="h-8 w-8 animate-spin text-primary" />
                  </div>
                ) : (
                  <div className="max-h-64 overflow-y-auto space-y-1">
                    {/* [FIXED] Loader profiles installed outside the Mojang manifest remain visible and selectable. */}
                    <div className="flex items-center justify-between gap-3">
                      <p className="text-caption font-medium text-text-muted">Installed profiles</p>
                      <button
                        type="button"
                        onClick={() => void refreshLocalVersions()}
                        disabled={isLoadingLocalVersions}
                        className="btn-secondary flex items-center gap-1.5 px-2 py-1 text-caption"
                        aria-label="Refresh installed Minecraft versions"
                      >
                        <RefreshCw className={`h-3.5 w-3.5 ${isLoadingLocalVersions ? 'animate-spin' : ''}`} />
                        Refresh
                      </button>
                    </div>
                    {isLoadingLocalVersions ? (
                      <div className="flex items-center gap-2 py-2 text-caption text-text-muted">
                        <Loader2 className="h-4 w-4 animate-spin" />
                        Checking versions folder…
                      </div>
                    ) : localVersions.length > 0 ? (
                      <div className="space-y-1">
                        {localVersions.map((versionId) => (
                          <button
                            key={versionId}
                            type="button"
                            onClick={() => handleSelectVersion(versionId)}
                            className={`w-full rounded-lg p-3 text-left transition-colors ${
                              selectedVersionId === versionId
                                ? 'border border-primary/30 bg-primary/10'
                                : 'hover:bg-surface-elevated'
                            }`}
                          >
                            <div className="flex items-center justify-between gap-3">
                              <div className="min-w-0">
                                <span className="badge-primary">Installed profile</span>
                                <span className="ml-2 break-all font-mono text-body">{versionId}</span>
                              </div>
                              {selectedVersionId === versionId && <CheckCircle className="h-5 w-5 shrink-0 text-primary" />}
                            </div>
                          </button>
                        ))}
                      </div>
                    ) : (
                      <p className="py-2 text-caption text-text-subtle">
                        No installed profiles found. Open the versions folder, add a profile, then refresh.
                      </p>
                    )}
                    {manifest && (
                      <div className="space-y-1">
                        <button
                          onClick={() => handleSelectVersion(manifest.latest.release)}
                          className={`w-full text-left p-3 rounded-lg transition-colors ${
                            selectedVersionId === manifest.latest.release ? 'bg-primary/10 border border-primary/30' : 'hover:bg-surface-elevated'
                          }`}
                        >
                          <div className="flex items-center justify-between">
                            <div className="flex items-center gap-2">
                              <span className="badge-success">Latest Release</span>
                              <span className="font-mono text-body">{manifest.latest.release}</span>
                            </div>
                            {selectedVersionId === manifest.latest.release && <CheckCircle className="h-5 w-5 text-primary" />}
                          </div>
                        </button>
                        <button
                          onClick={() => handleSelectVersion(manifest.latest.snapshot)}
                          className={`w-full text-left p-3 rounded-lg transition-colors ${
                            selectedVersionId === manifest.latest.snapshot ? 'bg-primary/10 border border-primary/30' : 'hover:bg-surface-elevated'
                          }`}
                        >
                          <div className="flex items-center justify-between">
                            <div className="flex items-center gap-2">
                              <span className="badge-warning">Latest Snapshot</span>
                              <span className="font-mono text-body">{manifest.latest.snapshot}</span>
                            </div>
                            {selectedVersionId === manifest.latest.snapshot && <CheckCircle className="h-5 w-5 text-primary" />}
                          </div>
                        </button>
                      </div>
                    )}

                    {filteredVersions.map((version) => (
                      <button
                        key={version.id}
                        onClick={() => handleSelectVersion(version.id)}
                        className={`w-full text-left p-3 rounded-lg transition-colors ${
                          selectedVersionId === version.id ? 'bg-primary/10 border border-primary/30' : 'hover:bg-surface-elevated'
                        }`}
                      >
                        <div className="flex items-center justify-between">
                          <div className="flex items-center gap-2">
                            <span className={`badge ${version.type === 'release' ? 'badge-primary' : version.type === 'snapshot' ? 'badge-warning' : 'badge'}`}>
                              {version.type}
                            </span>
                            <span className="font-mono text-body">{version.id}</span>
                          </div>
                          {selectedVersionId === version.id && <CheckCircle className="h-5 w-5 text-primary" />}
                        </div>
                      </button>
                    ))}

                    {filteredVersions.length === 0 && !versionsLoading && (
                      <div className="text-center py-8 text-text-subtle">No versions match your search</div>
                    )}
                  </div>
                )}
              </div>
            )}

            <button
                type="button"
                id="play-version-selector"
                ref={versionSelectorRef}
                onClick={() => {
                  handleToggleVersionMenu();
                }}
                aria-expanded={showVersionMenu}
                aria-controls="play-version-menu"
                aria-label={selectedVersionId ? 'Change selected Minecraft version' : 'Click to select version'}
                className={`w-full text-left flex items-center gap-3 rounded-md px-3 py-2 transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                selectedVersionId ? 'bg-surface-elevated' : 'bg-warning/10 border border-warning/30'
              }`}>
                <div className="flex h-9 w-9 items-center justify-center rounded-md bg-primary-muted text-primary">
                  <Cube className="h-4 w-4" />
                </div>
                <div className="flex-1 min-w-0">
                  <p className="font-medium truncate">
                    {selectedVersion?.id || selectedVersionId || 'No version selected'}
                  </p>
                  <p className="text-caption text-text-muted">
                    {selectedVersion
                      ? `${selectedVersion.type} • ${new Date(selectedVersion.releaseTime).toLocaleDateString()}`
                      : selectedVersionId ? 'Installed loader profile' : 'Click to select version'}
                  </p>
                </div>
                <ChevronDown className="h-4 w-4 shrink-0 text-text-muted" aria-hidden="true" />
              </button>
          </div>

            </div>
          </div>
          <div className="relative min-w-0 border-t border-border p-3 md:border-l md:border-t-0">
            <div className="min-w-0">
              <div className="min-w-0">
            <h2 className="mb-2 text-caption font-medium text-text-muted">Profile</h2>

            {showProfileMenu && (
              <div
                id="play-profile-menu"
                role="region"
                aria-labelledby="play-profile-selector"
                className="absolute right-0 top-full z-30 max-h-[calc(100vh-12rem)] w-[min(36rem,calc(100vw-20rem))] overflow-y-auto rounded-md border border-border-strong bg-surface p-4 shadow-elevated animate-in"
              >
                <div className="mb-3 flex items-center justify-between">
                  <h3 className="font-medium">Choose a profile</h3>
                  <button type="button" className="btn-ghost btn-icon" onClick={() => closeSelectors()} aria-label="Close profile selector">
                    <X className="h-4 w-4" />
                  </button>
                </div>
                <div className="space-y-4">
                  {profiles.map((profile) => (
                    <button
                      key={profile.id}
                      onClick={() => {
                        setActiveProfile(profile.id);
                        setSelectedVersion(profile.versionId);
                        setLaunchError(null);
                        closeSelectors();
                      }}
                      className={`w-full text-left rounded-md border border-transparent p-3 transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                        profile.id === activeProfileId ? 'bg-primary/10 border border-primary/30' : 'hover:bg-surface-elevated'
                      }`}
                    >
                      <div className="flex items-center justify-between">
                        <div className="min-w-0">
                          <p className="truncate font-medium" title={profile.name}>
                            {profile.name} {profile.isDefault && <span className="badge-primary text-xs ml-2">Default</span>}
                          </p>
                          <p className="text-caption text-text-muted">{profile.memory.max}MB max RAM</p>
                        </div>
                        {profile.id === activeProfileId && <CheckCircle className="h-5 w-5 text-primary" />}
                      </div>
                    </button>
                  ))}
                  <button
                    onClick={() => {
                      const profile = createProfile({
                        name: `Profile ${profiles.length + 1}`,
                        versionId: manifest?.latest.release || 'latest-release',
                        gameDir: '',
                        javaArgs: '',
                        memory: settings.game.defaultMemory,
                        resourcePacks: [],
                        isDefault: false,
                      });
                      setActiveProfile(profile.id);
                      closeSelectors();
                    }}
                    className="btn-secondary w-full justify-center"
                  >
                    <Plus className="h-4 w-4 mr-1" />
                    Create New Profile
                  </button>
                </div>
              </div>
            )}

            {activeProfile && (
              <button
                type="button"
                id="play-profile-selector"
                ref={profileSelectorRef}
                onClick={() => {
                  const shouldOpen = !showProfileMenu;
                  closeSelectors();
                  setShowProfileMenu(shouldOpen);
                }}
                aria-expanded={showProfileMenu}
                aria-controls="play-profile-menu"
                aria-label={`Change profile. Current profile: ${activeProfile.name}`}
                className="flex w-full items-center gap-3 rounded-md bg-surface-elevated px-3 py-2 text-left transition-colors hover:bg-border focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
              >
                <div className="flex h-9 w-9 items-center justify-center rounded-md bg-primary-muted text-primary">
                  <Cube className="h-4 w-4" />
                </div>
                <div className="flex-1 min-w-0">
                  <p className="font-medium truncate">{activeProfile.name}</p>
                  <p className="text-caption text-text-muted">{activeProfile.memory.max}MB max RAM</p>
                </div>
                <ChevronDown className="h-4 w-4 shrink-0 text-text-muted" aria-hidden="true" />
              </button>
            )}

            {!activeProfile && (
              <button
                type="button"
                id="play-profile-selector"
                ref={profileSelectorRef}
                onClick={() => {
                  const shouldOpen = !showProfileMenu;
                  closeSelectors();
                  setShowProfileMenu(shouldOpen);
                }}
                aria-expanded={showProfileMenu}
                aria-controls="play-profile-menu"
                className="flex w-full items-center gap-3 rounded-md border border-warning/40 bg-warning-muted px-3 py-2 text-left focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
              >
                <div className="flex h-9 w-9 items-center justify-center rounded-md bg-surface text-warning">
                  <AlertCircle className="h-6 w-6" />
                </div>
                <div>
                  <p className="font-medium">No profile selected</p>
                  <p className="text-caption text-text-muted">Click to create or select a profile</p>
                </div>
                <ChevronDown className="ml-auto h-4 w-4 shrink-0 text-text-muted" aria-hidden="true" />
              </button>
            )}
          </div>
              </div>
            </div>
          </div>

          {enabledPacks.length > 0 && (
            <div className="rounded-lg border border-border bg-surface p-4">
              <h2 className="text-title font-semibold mb-3">Active texture packs</h2>
              <div className="flex flex-wrap gap-2">
                {enabledPacks.map((pack) => (
                  <div key={pack.id} className="flex max-w-full items-center gap-2 rounded-md border border-border px-2.5 py-1 text-small text-text-muted">
                    <Image className="h-3.5 w-3.5" />
                    <span className="truncate">{pack.name}</span>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>

        <div className="space-y-4">
          <SkinPreview
            playerName={activeAccount?.username || null}
            accountType={activeAccount?.type}
            skinUrl={activeSkin?.url}
            variant={activeSkin?.variant}
            onAddAccount={() => {
              requestAddAccountDialog();
              setActiveTab('accounts');
            }}
          />

        </div>

      </div>

      <LauncherNews feedUrl={settings.newsFeedUrl} />

    </div>
  );
}