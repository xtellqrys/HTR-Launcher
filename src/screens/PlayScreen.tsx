import React, { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { MicrosoftMark } from '../components/MicrosoftMark';
import { MinecraftSkinHead } from '../components/MinecraftSkinHead';
import { TypingWordmark } from '../components/TypingWordmark';
import { useAppStore } from '../stores/appStore';
import { useAccountStore } from '../stores/appStore';
import { useVersionStore } from '../stores/appStore';
import { useProfileStore } from '../stores/appStore';
import { useTexturePackStore } from '../stores/appStore';
import { useMusicStore } from '../stores/appStore';
import { Play, User, Box as Cube, Loader2, AlertCircle, CheckCircle, Plus, ChevronDown, Image, FolderOpen, RefreshCw, Search, Settings as SettingsIcon, X, Shirt, Upload, RotateCcw } from 'lucide-react';
import { convertFileSrc, isTauri } from '@tauri-apps/api/core';
import { listen } from '@tauri-apps/api/event';
import { getCurrentWindow } from '@tauri-apps/api/window';
import { AnchoredPopover } from '../components/AnchoredPopover';
import { AnchoredSelect } from '../components/AnchoredSelect';
import { LauncherNews } from '../components/LauncherNews';
import { getPerformanceJvmArgs } from '../lib/performance';
import { createHtrThemeConfig } from '../lib/themes';
import { getMinecraftTextureUrl } from '../lib/minecraftSkin';
import {
  getProfileVersionId,
  getMinecraftVersion,
  getSupportedHtrVersion,
  getVersionedGameDirectory,
  isVersionAtLeast120,
  HTR_CLIENT_VERSIONS,
} from '../lib/htrVersions';
import { ensureHtrFabricProfile } from '../lib/htrClientSetup';
import {
  authenticateOffline,
  authenticateMicrosoft,
  cancelGameLaunch,
  deleteAccountSkin,
  getMinecraftDirectory,
  getMediaGameBridge,
  launchGame,
  listLocalVersions,
  openVersionsFolder,
  detectJava,
  prepareMinecraftVersion,
  refreshAccount,
  resetMinecraftSkin,
  saveAccountSkin,
  selectFile,
  showMessage,
  uploadMinecraftSkin,
} from '../tauri-commands';

const FEATURED_VERSION_ID = '1.21.11';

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
    activePopoverId,
    setActivePopover,
    logs,
    setLaunchLogExpanded,
  } = useAppStore();
  const { accounts, activeAccountId, addAccount, setActiveAccount, updateAccount, refreshAccount: refreshAccountStore } = useAccountStore();
  const {
    versions,
    manifest,
    selectedVersionId: storedSelectedVersionId,
    setSelectedVersion,
    fetchVersions,
    filter,
    setFilter,
    search,
    setSearch,
    isLoading: versionsLoading,
  } = useVersionStore();
  const { profiles, activeProfileId, createProfile, updateProfile, setActiveProfile } = useProfileStore();
  const { packs } = useTexturePackStore();

  const activeProfile = profiles.find(p => p.id === activeProfileId);
  const selectedVersionId = getProfileVersionId(
    activeProfile?.versionId,
    manifest?.latest.release,
    storedSelectedVersionId,
  );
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
  const loaderName = loaderMatch
    ? `${loaderMatch[1][0].toUpperCase()}${loaderMatch[1].slice(1)}`
    : selectedVersionId ? 'Vanilla' : 'Not selected';
  const memoryMax = activeProfile?.memory.max ?? settings.game.defaultMemory.max;
  const memoryLabel = memoryMax >= 1024
    ? `${(memoryMax / 1024).toLocaleString(undefined, { maximumFractionDigits: 1 })} GB`
    : `${memoryMax} MB`;
  const versionSummary = selectedVersionId
    ? loaderMatch
      ? `${loaderMatch[2]} with ${loaderMatch[1][0].toUpperCase()}${loaderMatch[1].slice(1)}`
      : `Minecraft ${selectedVersionId}`
    : 'Select a version below';

  const showAccountMenu = activePopoverId === 'play-account';
  const showVersionMenu = activePopoverId === 'play-version';
  const showProfileMenu = activePopoverId === 'play-profile';
  const [isPreparingVersion, setIsPreparingVersion] = useState(false);
  const [recommendedSetupVersion, setRecommendedSetupVersion] = useState<string | null>(null);
  const [isAuthenticatingMicrosoft, setIsAuthenticatingMicrosoft] = useState(false);
  const [isSkinBusy, setIsSkinBusy] = useState(false);
  const [skinVariant, setSkinVariant] = useState<'classic' | 'slim'>('classic');
  const [skinToast, setSkinToast] = useState<{ kind: 'success' | 'error'; message: string } | null>(null);
  const [localVersions, setLocalVersions] = useState<string[]>([]);
  const [isLoadingLocalVersions, setIsLoadingLocalVersions] = useState(false);
  const [offlineUsername, setOfflineUsername] = useState('');
  const [launchError, setLaunchError] = useState<string | null>(null);
  const accountSelectorRef = useRef<HTMLButtonElement>(null);
  const versionSelectorRef = useRef<HTMLButtonElement>(null);
  const profileSelectorRef = useRef<HTMLButtonElement>(null);
  const skinHeadUrl = activeAccount?.localSkin?.path && isTauri()
    ? convertFileSrc(activeAccount.localSkin.path)
    : getMinecraftTextureUrl(activeSkin?.url);

  useEffect(() => {
    setSkinVariant(activeAccount?.skinVariant ?? activeAccount?.localSkin?.variant ?? activeSkin?.variant ?? 'classic');
  }, [activeAccount?.id, activeAccount?.skinVariant, activeAccount?.localSkin?.variant, activeSkin?.variant]);

  useEffect(() => {
    if (!skinToast) return;
    const timeout = window.setTimeout(() => setSkinToast(null), 3600);
    return () => window.clearTimeout(timeout);
  }, [skinToast]);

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

  const visibleLocalVersions = localVersions.filter(isVersionAtLeast120);
  const filteredVersions = versions
    .filter((version) => isVersionAtLeast120(version.id))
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
      const baseDirectory = activeProfile?.gameDir || settings.game.gameDirectory || await getMinecraftDirectory();
      const gameDir = getVersionedGameDirectory(
        baseDirectory,
        getMinecraftVersion(selectedVersionId || ''),
      );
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
    setActivePopover(shouldOpen ? 'play-version' : null);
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
    setActivePopover(null);
    if (restoreFocus && activeSelector?.current) {
      requestAnimationFrame(() => activeSelector.current?.focus());
    }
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
      const baseDirectory = configuredGameDir || await getMinecraftDirectory();
      const minecraftVersion = getMinecraftVersion(selectedVersionId);
      const gameDir = getVersionedGameDirectory(baseDirectory, minecraftVersion);
      throwIfLaunchCancelled();
      const supportedHtrVersion = getSupportedHtrVersion(selectedVersionId);
      const javaPath = supportedHtrVersion
        ? settings.game.javaPath || ''
        : settings.game.javaPath || (await detectJava())[0] || '';
      throwIfLaunchCancelled();
      if (!javaPath && !supportedHtrVersion) {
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

      throwIfLaunchCancelled();
      const htrTheme = createHtrThemeConfig(
        settings.theme,
        settings.background,
        settings.glassIntensity,
        settings.solidMode,
        settings.reduceMotion,
      );
      const result = await launchGame({
        account: accountForLaunch,
        versionId: selectedVersionId,
        gameDir,
        profileName: activeProfile?.name || 'Default',
        javaPath,
        jvmArgs,
        memory,
        resourcePacks: enabledPacks.map(p => p.path),
        htrTheme,
        applyLauncherTheme: settings.game.applyLauncherTheme,
        offlineSkinVariant: accountForLaunch.type === 'offline' && accountForLaunch.localSkin
          ? accountForLaunch.localSkin.variant
          : undefined,
      });

      if (result.success) {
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
      const message = error instanceof Error
        ? error.message
        : typeof error === 'string'
          ? error
          : error && typeof error === 'object' && 'message' in error && typeof error.message === 'string'
            ? error.message
            : 'Launch failed';
      if (useAppStore.getState().launchCancelRequested || message.toLowerCase().includes('launch cancelled')) {
        addLog({ level: 'info', message: 'Game launch cancelled' });
      } else {
        setLaunchError(message);
        addLog({ level: 'error', message: `Launch failed: ${message}`, context: { error: message } });
        setLaunchLogExpanded(true);
      }
      clearLaunchCancelRequest();
      setIsLaunching(false);
      setLaunchProgress(null);
    }
  };

  const handleCopyFailureDiagnostics = async () => {
    const diagnostics = {
      application: '.gg/htrdx',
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

  const handleSkinVariantChange = (variant: 'classic' | 'slim') => {
    setSkinVariant(variant);
    if (!activeAccount) return;
    updateAccount(activeAccount.id, {
      skinVariant: variant,
      localSkin: activeAccount.localSkin
        ? { ...activeAccount.localSkin, variant }
        : undefined,
    });
  };

  const handleUploadSkin = async () => {
    if (!activeAccount || isSkinBusy) return;
    setIsSkinBusy(true);
    let remoteUploadComplete = false;
    try {
      if (!isTauri()) throw new Error('Skin uploads are available in the desktop launcher.');
      const filePath = await selectFile({
        title: 'Choose a Minecraft skin PNG',
        filters: [{ name: 'PNG skin', extensions: ['png'] }],
      });
      if (!filePath) return;

      let accountForUpload = activeAccount;
      if (activeAccount.type === 'microsoft') {
        if (!activeAccount.accessToken || (activeAccount.expiresAt && activeAccount.expiresAt <= Date.now() + 60_000)) {
          accountForUpload = await refreshAccount(activeAccount);
          updateAccount(activeAccount.id, accountForUpload);
        }
        if (!accountForUpload.accessToken) {
          throw new Error('Microsoft account refresh did not return a valid Minecraft access token. Sign in again.');
        }
        await uploadMinecraftSkin(accountForUpload.accessToken, filePath, skinVariant);
        remoteUploadComplete = true;
      } else if (activeAccount.type !== 'offline') {
        throw new Error('Skin uploads are supported for Microsoft and offline accounts.');
      }

      const savedPath = await saveAccountSkin(activeAccount.id, filePath);
      const fileName = filePath.split(/[\\/]/).pop() || 'skin.png';
      updateAccount(activeAccount.id, {
        skinVariant,
        localSkin: { path: savedPath, fileName, variant: skinVariant },
      });
      setSkinToast({ kind: 'success', message: activeAccount.type === 'microsoft' ? 'Skin uploaded to your Minecraft account.' : 'Skin saved for offline play.' });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      const notice = remoteUploadComplete
        ? `Skin uploaded to Minecraft, but its local preview could not be saved: ${message}`
        : message;
      setSkinToast({ kind: 'error', message: notice });
      addLog({ level: 'error', message: 'Could not upload or save Minecraft skin', context: { error: notice } });
    } finally {
      setIsSkinBusy(false);
    }
  };

  const handleResetSkin = async () => {
    if (!activeAccount || isSkinBusy) return;
    setIsSkinBusy(true);
    let remoteResetComplete = false;
    try {
      if (!isTauri()) throw new Error('Skin management is available in the desktop launcher.');
      if (activeAccount.type === 'microsoft') {
        let accountForReset = activeAccount;
        if (!activeAccount.accessToken || (activeAccount.expiresAt && activeAccount.expiresAt <= Date.now() + 60_000)) {
          accountForReset = await refreshAccount(activeAccount);
          updateAccount(activeAccount.id, accountForReset);
        }
        if (!accountForReset.accessToken) {
          throw new Error('Microsoft account refresh did not return a valid Minecraft access token. Sign in again.');
        }
        await resetMinecraftSkin(accountForReset.accessToken);
        remoteResetComplete = true;
      } else if (activeAccount.type !== 'offline') {
        throw new Error('Skin reset is supported for Microsoft and offline accounts.');
      }

      try {
        await deleteAccountSkin(activeAccount.id);
      } catch (error) {
        if (!remoteResetComplete) throw error;
        const message = error instanceof Error ? error.message : String(error);
        updateAccount(activeAccount.id, {
          localSkin: undefined,
          skinVariant: 'classic',
          profile: activeAccount.profile
            ? { ...activeAccount.profile, skins: [] }
            : undefined,
        });
        setSkinVariant('classic');
        setSkinToast({ kind: 'error', message: `Minecraft skin reset, but the launcher could not remove its local copy: ${message}` });
        return;
      }
      updateAccount(activeAccount.id, {
        localSkin: undefined,
        skinVariant: 'classic',
        profile: remoteResetComplete && activeAccount.profile
          ? { ...activeAccount.profile, skins: [] }
          : activeAccount.profile,
      });
      setSkinVariant('classic');
      setSkinToast({ kind: 'success', message: 'Skin reset to the default.' });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      setSkinToast({ kind: 'error', message });
      addLog({ level: 'error', message: 'Could not reset Minecraft skin', context: { error: message } });
    } finally {
      setIsSkinBusy(false);
    }
  };

  const handleOpenVersionsFolder = async () => {
    try {
      const baseDirectory = activeProfile?.gameDir || settings.game.gameDirectory || await getMinecraftDirectory();
      const gameDir = getVersionedGameDirectory(
        baseDirectory,
        getMinecraftVersion(selectedVersionId || FEATURED_VERSION_ID),
      );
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

      const baseDirectory = activeProfile?.gameDir || settings.game.gameDirectory || await getMinecraftDirectory();
      const gameDir = getVersionedGameDirectory(baseDirectory, FEATURED_VERSION_ID);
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

  const handleRecommendedFabricSetup = async (minecraftVersion: string) => {
    if (recommendedSetupVersion !== null) return;
    setRecommendedSetupVersion(minecraftVersion);
    try {
      const baseDirectory = activeProfile?.gameDir || settings.game.gameDirectory || await getMinecraftDirectory();
      const profile = await ensureHtrFabricProfile(baseDirectory, minecraftVersion);
      setSelectedVersion(profile.versionId);
      if (activeProfile) updateProfile(activeProfile.id, { versionId: profile.versionId });
      closeSelectors(true);
      addLog({
        level: 'info',
        message: `Prepared recommended Fabric profile for Minecraft ${minecraftVersion}`,
        context: {
          gameDir: profile.gameDirectory,
          versionId: profile.versionId,
          loaderVersion: profile.loaderVersion,
          loaderInstalled: profile.installed,
        },
      });
      setActiveTab('find-mods');
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({
        level: 'error',
        message: `Could not prepare Fabric for Minecraft ${minecraftVersion}`,
        context: { error: message },
      });
      showMessage({ title: 'Fabric Setup Failed', message, kind: 'error' });
    } finally {
      setRecommendedSetupVersion(null);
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
    if (selectedVersionId && storedSelectedVersionId !== selectedVersionId) {
      setSelectedVersion(selectedVersionId);
    }
  }, [selectedVersionId, setSelectedVersion, storedSelectedVersionId]);

  return (
    <div className="play-screen max-w-7xl mx-auto space-y-5 animate-in">
      {isLaunching && launchProgress && createPortal(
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
              <TypingWordmark className="launch-ring-wordmark" reducedMotion={settings.reduceMotion} />
            </div>
            <p className="launch-experience-brand">.GG/HTRDX</p>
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
        </div>,
        document.body
      )}
      <section className="play-hero relative isolate overflow-hidden rounded-xl p-6 sm:p-8">
        <div className="relative z-10">
          <p className="play-section-label">Dashboard</p>
          <div className="mt-3 flex flex-wrap items-start justify-between gap-4">
            <h1 className="flex items-center gap-2 text-2xl font-semibold leading-tight sm:text-3xl">
              {activeAccount && <MinecraftSkinHead account={activeAccount} size={32} />}
              <span>
                Welcome back,{' '}
                <span className="play-welcome-name inline-block max-w-[min(48vw,25rem)] truncate align-bottom" title={playerName}>
                  {playerName}
                </span>
              </span>
            </h1>
            <div className="play-status-row flex min-w-0 flex-wrap items-center gap-x-2 gap-y-1" data-online={accountIsOnline}>
              <span className={`h-2 w-2 rounded-full ${accountIsOnline ? 'bg-success' : 'bg-text-subtle'}`} aria-hidden="true" />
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
        </div>
      </section>

      <div className="play-dashboard-grid grid gap-5">
        <div className="play-primary-column space-y-4">
          <div className="play-selectors grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <div className="glass-surface relative min-w-0 rounded-lg p-4">
              <div className="min-w-0">
            <h2 className="play-section-label">Account</h2>

            <AnchoredPopover
              id="play-account-menu"
              label="Choose an account"
              anchor={accountSelectorRef.current}
              open={showAccountMenu}
              onClose={() => closeSelectors()}
              width={500}
              className="overflow-y-auto p-4"
            >
              <>
                <div className="mb-3 flex items-center justify-between">
                  <h3 className="font-medium">Choose an account</h3>
                  <button type="button" className="btn-ghost btn-icon" onClick={() => closeSelectors()} aria-label="Close account selector">
                    <X className="h-4 w-4" />
                  </button>
                </div>
                <button
                  data-popover-item="true"
                  onClick={handleMicrosoftAuth}
                  disabled={isAuthenticatingMicrosoft}
                  className="btn-secondary w-full justify-center gap-3 py-3"
                >
                  <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-blue-600">
                    <MicrosoftMark className="h-5 w-5" />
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

                <section className="mb-3 space-y-2 rounded-lg border border-border p-3">
                  <div>
                    <p className="text-caption font-medium text-text-muted">HTR Client versions</p>
                    <p className="text-caption text-text-subtle">Each version uses its own Fabric profile and game folder.</p>
                  </div>
                  {HTR_CLIENT_VERSIONS.map(({ minecraftVersion, loaderVersion }) => {
                    const versionId = `fabric-loader-${loaderVersion}-${minecraftVersion}`;
                    return (
                      <button
                        key={minecraftVersion}
                        type="button"
                        data-popover-item="true"
                        onClick={() => handleSelectVersion(versionId)}
                        className={`w-full rounded-lg p-3 text-left transition-colors ${
                          selectedVersionId === versionId
                            ? 'border border-primary/30 bg-primary/10'
                            : 'hover:bg-surface-elevated'
                        }`}
                      >
                        <div className="flex items-center justify-between gap-3">
                          <div>
                            <span className="badge-primary">HTR Client</span>
                            <span className="ml-2 font-mono text-body">Minecraft {minecraftVersion}</span>
                          </div>
                          {selectedVersionId === versionId && <CheckCircle className="h-5 w-5 shrink-0 text-primary" />}
                        </div>
                      </button>
                    );
                  })}
                </section>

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
                    data-popover-item="true"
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
                        data-popover-item="true"
                        onClick={() => handleSelectAccount(account.id)}
                        className={`w-full flex items-center justify-between p-3 rounded-lg transition-colors ${
                          account.id === activeAccount?.id
                            ? 'bg-primary/10 border border-primary/30'
                            : 'hover:bg-surface-elevated'
                        }`}
                      >
                        <div className="flex items-center gap-3">
                          <MinecraftSkinHead account={account} size={32} />
                          <div className="min-w-0">
                            <p className="truncate font-medium" title={account.username}>{account.username}</p>
                            {account.type === 'microsoft' ? (
                              <span className="inline-flex items-center gap-1 text-caption text-text-muted" aria-label="Microsoft account" title="Microsoft account">
                                <MicrosoftMark className="h-4 w-4" />
                              </span>
                            ) : (
                              <p className="text-caption text-text-muted capitalize">{account.type}</p>
                            )}
                          </div>
                        </div>
                        {account.id === activeAccount?.id && <CheckCircle className="h-5 w-5 text-primary" />}
                      </button>
                    ))}
                  </div>
                )}
                <button
                  type="button"
                  data-popover-item="true"
                  className="btn-ghost w-full justify-start px-2"
                  onClick={() => {
                    closeSelectors();
                    setActiveTab('accounts');
                  }}
                >
                  Manage accounts
                </button>
              </>
            </AnchoredPopover>

            <button
                type="button"
                id="play-account-selector"
                ref={accountSelectorRef}
                onClick={() => {
                  if (activeAccount) {
                    const shouldOpen = !showAccountMenu;
                    closeSelectors();
                    setActivePopover(shouldOpen ? 'play-account' : null);
                  } else {
                    requestAddAccountDialog();
                    setActiveTab('accounts');
                  }
                }}
                aria-expanded={showAccountMenu}
                aria-controls="play-account-menu"
                aria-label={activeAccount ? `Manage account ${activeAccount.username}` : 'Add account'}
                className={`w-full text-left flex items-center gap-3 rounded-md px-3 py-3 transition-all duration-fast hover:-translate-y-px focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                activeAccount ? 'bg-surface-elevated hover:bg-surface' : 'bg-warning-muted'
              }`}>
                {activeAccount
                  ? <MinecraftSkinHead account={activeAccount} size={32} />
                  : <User className="h-6 w-6 text-primary" aria-hidden="true" />}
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
          <div className="glass-surface relative min-w-0 rounded-lg p-4">
            <div className="min-w-0">
              <div className="min-w-0">
              <h2 className="play-section-label">Version</h2>

            <AnchoredPopover
              id="play-version-menu"
              label="Choose a Minecraft version"
              anchor={versionSelectorRef.current}
              open={showVersionMenu}
              onClose={() => closeSelectors()}
              width={520}
              align="center"
              className="overflow-y-auto p-4"
            >
              <>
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
                  <AnchoredSelect
                    id="play-version-filter"
                    label="Filter Minecraft versions"
                    value={filter}
                    onChange={(value) => setFilter(value as typeof filter)}
                    className="w-auto"
                    options={[
                      { value: 'all', label: 'All' },
                      { value: 'release', label: 'Releases' },
                      { value: 'snapshot', label: 'Snapshots' },
                    ]}
                  />
                </div>

                <section className="space-y-2 rounded-lg border border-primary/20 p-3">
                  <div>
                    <p className="text-caption font-medium text-text-muted">Recommended for HTR Client</p>
                    <p className="text-caption text-text-subtle">
                      Install a stable Fabric Loader profile, then choose which HTR Client jar to install.
                    </p>
                  </div>
                  {HTR_CLIENT_VERSIONS.map(({ minecraftVersion, javaVersion }) => (
                    <button
                      key={minecraftVersion}
                      type="button"
                      data-popover-item="true"
                      onClick={() => void handleRecommendedFabricSetup(minecraftVersion)}
                      disabled={recommendedSetupVersion !== null || isPreparingVersion}
                      aria-busy={recommendedSetupVersion === minecraftVersion}
                      className="w-full rounded-lg border border-primary/20 bg-primary/5 p-3 text-left transition-colors hover:bg-primary/10 disabled:opacity-60"
                    >
                      <div className="flex items-center justify-between gap-3">
                        <div className="min-w-0">
                          <div className="flex flex-wrap items-center gap-2">
                            <span className="badge-primary">Recommended</span>
                            <span className="font-mono text-body">Minecraft {minecraftVersion}</span>
                          </div>
                          <p className="mt-1 text-caption text-text-muted">
                            Stable Fabric Loader · Java {javaVersion}
                          </p>
                        </div>
                        {recommendedSetupVersion === minecraftVersion
                          ? <Loader2 className="h-5 w-5 shrink-0 animate-spin text-primary" />
                          : <span className="text-small text-primary">Install + Find Mods</span>}
                      </div>
                    </button>
                  ))}
                </section>

                <button
                  type="button"
                  data-popover-item="true"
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
                    ) : visibleLocalVersions.length > 0 ? (
                      <div className="space-y-1">
                        {visibleLocalVersions.map((versionId) => (
                          <button
                            key={versionId}
                            type="button"
                            data-popover-item="true"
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
                        No installed profiles for Minecraft 1.20 or newer. Open the versions folder, add one, then refresh.
                      </p>
                    )}
                    {manifest && (
                      <div className="space-y-1">
                        {isVersionAtLeast120(manifest.latest.release) && <button
                          data-popover-item="true"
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
                        </button>}
                        {isVersionAtLeast120(manifest.latest.snapshot) && <button
                          data-popover-item="true"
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
                        </button>}
                      </div>
                    )}

                    {filteredVersions.map((version) => (
                      <button
                        key={version.id}
                        data-popover-item="true"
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
              </>
            </AnchoredPopover>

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
                className={`w-full text-left flex items-center gap-3 rounded-md px-3 py-3 transition-all duration-fast hover:-translate-y-px focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                selectedVersionId ? 'bg-surface-elevated' : 'bg-warning-muted'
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
          <div className="glass-surface relative min-w-0 rounded-lg p-4">
            <div className="min-w-0">
              <div className="min-w-0">
            <h2 className="play-section-label">Profile</h2>

            <AnchoredPopover
              id="play-profile-menu"
              label="Choose a profile"
              anchor={profileSelectorRef.current}
              open={showProfileMenu}
              onClose={() => closeSelectors()}
              width={360}
              align="right"
              className="overflow-y-auto p-4"
            >
              <>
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
                      data-popover-item="true"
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
                    data-popover-item="true"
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
              </>
            </AnchoredPopover>

            {activeProfile && (
              <button
                type="button"
                id="play-profile-selector"
                ref={profileSelectorRef}
                onClick={() => {
                  const shouldOpen = !showProfileMenu;
                  closeSelectors();
                  setActivePopover(shouldOpen ? 'play-profile' : null);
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
                  setActivePopover(shouldOpen ? 'play-profile' : null);
                }}
                aria-expanded={showProfileMenu}
                aria-controls="play-profile-menu"
                className="flex w-full items-center gap-3 rounded-md bg-warning-muted px-3 py-3 text-left transition-all duration-fast hover:-translate-y-px focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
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

          <div className="glass-surface relative flex min-w-0 flex-col rounded-lg p-4">
            <h2 className="play-section-label">Skin</h2>
            <div className="flex min-w-0 items-center gap-3">
              <div
                className="relative h-10 w-10 shrink-0 overflow-hidden rounded-md border border-border bg-primary-muted"
                role={skinHeadUrl ? 'img' : undefined}
                aria-label={skinHeadUrl ? `${playerName}'s skin preview` : undefined}
                style={skinHeadUrl ? {
                  backgroundImage: `url("${skinHeadUrl}")`,
                  backgroundPosition: '14.2857% 14.2857%',
                  backgroundSize: '800% 800%',
                } : undefined}
              >
                {!skinHeadUrl && <Shirt className="absolute inset-2 h-6 w-6 text-primary" aria-hidden="true" />}
              </div>
              <div className="min-w-0">
                <p className="truncate font-medium" title={activeAccount?.localSkin?.fileName || undefined}>
                  {activeAccount?.localSkin?.fileName || (activeSkin ? 'Minecraft account skin' : 'Default skin')}
                </p>
                <p className="truncate text-caption text-text-muted">
                  {activeAccount ? `${activeAccount.username} · ${skinVariant === 'slim' ? 'Slim' : 'Classic'}` : 'Select an account to manage skins'}
                </p>
              </div>
            </div>
            <button
              type="button"
              onClick={() => void handleUploadSkin()}
              disabled={!activeAccount || activeAccount.type === 'mojang' || isSkinBusy}
              className="btn-secondary mt-3 w-full justify-center gap-2 px-3 py-2 text-caption"
              title={activeAccount?.type === 'mojang' ? 'Mojang password accounts are no longer supported for skin uploads.' : undefined}
            >
              {isSkinBusy ? <Loader2 className="h-4 w-4 animate-spin" /> : <Upload className="h-4 w-4" />}
              Upload skin
            </button>
            <div className="mt-3 flex items-center gap-1" role="group" aria-label="Skin model">
              {(['classic', 'slim'] as const).map((variant) => (
                <button
                  key={variant}
                  type="button"
                  aria-pressed={skinVariant === variant}
                  onClick={() => handleSkinVariantChange(variant)}
                  disabled={!activeAccount}
                  className={`flex-1 rounded-md px-2 py-1.5 text-caption capitalize transition-colors ${
                    skinVariant === variant ? 'bg-primary/15 text-primary' : 'text-text-muted hover:bg-surface-elevated'
                  }`}
                >
                  {variant}
                </button>
              ))}
            </div>
            {activeAccount?.type === 'offline' && (
              <p className="mt-1 text-[10px] leading-snug text-text-subtle">
                Offline model shape is determined by the Minecraft profile.
              </p>
            )}
            <button
              type="button"
              onClick={() => void handleResetSkin()}
              disabled={!activeAccount || isSkinBusy || (!activeAccount.localSkin && !activeSkin)}
              className="btn-ghost mt-2 w-full justify-center px-2 py-1 text-caption"
            >
              <RotateCcw className="mr-1.5 h-3.5 w-3.5" />
              Reset to default
            </button>
          </div>
          </div>

          <section className="glass-surface space-y-3 rounded-lg p-4" aria-label="Launch controls">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <p className="flex items-center gap-2 text-caption text-text-muted" role="status" aria-live="polite">
                <span className={`h-2 w-2 rounded-full ${canLaunch && !isLaunching ? 'bg-success' : 'bg-text-subtle'}`} aria-hidden="true" />
                {isLaunching
                  ? launchProgress?.stage || 'Launching...'
                  : canLaunch
                    ? 'Ready to launch'
                    : !activeAccount
                      ? 'Add an account to play'
                      : !selectedVersionId
                        ? 'Select a version to play'
                        : 'Preparing the selected version'}
              </p>
              <div className="flex w-full gap-2 sm:w-auto sm:flex-1">
                <button
                  type="button"
                  onClick={handleLaunch}
                  disabled={isLaunching || !canLaunch}
                  className={[
                    'btn-primary launch-button min-h-12 flex-1 justify-center gap-2 rounded-xl px-6 py-3 text-body',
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
                  <span>{isPreparingVersion ? 'Preparing version...' : isLaunching ? 'Launching...' : 'Play'}</span>
                </button>
                <button
                  type="button"
                  onClick={() => setActiveTab('settings')}
                  className="btn-secondary btn-icon h-12 w-12 shrink-0"
                  aria-label="Open launch settings"
                  title="Launch settings"
                >
                  <SettingsIcon className="h-5 w-5" />
                </button>
                {isLaunching && launchProgress?.stage !== 'Game started!' && (
                  <button
                    type="button"
                    onClick={() => void handleCancelLaunch()}
                    disabled={launchProgress?.stage === 'Cancelling launch...'}
                    className="btn-secondary btn-icon h-12 w-12 shrink-0 text-danger hover:bg-danger-muted"
                    aria-label="Cancel game launch"
                    title="Cancel game launch"
                  >
                    {launchProgress?.stage === 'Cancelling launch...'
                      ? <Loader2 className="h-5 w-5 animate-spin" />
                      : <X className="h-5 w-5" />}
                  </button>
                )}
              </div>
            </div>
            {launchProgress && (
              <div className="launch-progress space-y-2" role="status" aria-live="polite">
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
                  <div className="launch-progress-fill h-full" style={{ width: `${launchProgress.progress}%` }} />
                </div>
              </div>
            )}
            {launchError && (
              <div className="rounded-md border border-danger/50 bg-danger-muted p-3" role="alert">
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
          </section>

          {enabledPacks.length > 0 && (
            <div className="glass-surface rounded-lg p-4">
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

        <section className="play-glance glass-surface" aria-labelledby="play-glance-title">
          <h2 id="play-glance-title" className="play-section-label">At a glance</h2>
          <dl>
            <div><dt>Instances</dt><dd>{profiles.length}</dd></div>
            <div><dt>Memory</dt><dd>{memoryLabel}</dd></div>
            <div><dt>Loader</dt><dd>{loaderName}</dd></div>
            <div><dt>Client</dt><dd>{selectedVersionId || 'Not selected'}</dd></div>
          </dl>
        </section>

      </div>

      {skinToast && (
        <div
          className={`fixed bottom-5 right-5 z-50 max-w-sm rounded-lg border p-4 shadow-xl ${
            skinToast.kind === 'success' ? 'border-success/40 bg-surface-elevated' : 'border-danger/50 bg-danger-muted'
          }`}
          role={skinToast.kind === 'error' ? 'alert' : 'status'}
          aria-live={skinToast.kind === 'error' ? 'assertive' : 'polite'}
        >
          <div className="flex items-start gap-2">
            {skinToast.kind === 'success'
              ? <CheckCircle className="mt-0.5 h-4 w-4 shrink-0 text-success" aria-hidden="true" />
              : <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-danger" aria-hidden="true" />}
            <p className="text-caption">{skinToast.message}</p>
          </div>
        </div>
      )}

      <LauncherNews feedUrl={settings.newsFeedUrl} />

    </div>
  );
}