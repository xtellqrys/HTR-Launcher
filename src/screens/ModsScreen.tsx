import { useCallback, useEffect, useRef, useState } from 'react';
import { AlertCircle, CheckCircle2, Download, FolderOpen, Loader2, Search, ShieldCheck, Trash2, X } from 'lucide-react';
import { isTauri } from '@tauri-apps/api/core';
import { getCurrentWebview } from '@tauri-apps/api/webview';
import { useAppStore, useProfileStore, useVersionStore } from '../stores/appStore';
import { trapTabFocus } from '../lib/focus';
import {
  getMinecraftDirectory,
  installLocalMods,
  installFabricLoader,
  installModFromUrl,
  listInstalledMods,
  openModsFolder as openModsFolderInExplorer,
  setModEnabled,
  searchCurseForge,
  showMessage,
  uninstallMod,
  type CurseForgeMod,
  type InstalledMod,
} from '../tauri-commands';

interface ModrinthProject {
  project_id: string;
  slug: string;
  title: string;
  description: string;
  icon_url?: string;
  downloads: number;
}

interface ModrinthVersion {
  id: string;
  project_id: string;
  version_number: string;
  name: string;
  game_versions: string[];
  loaders: string[];
  files: Array<{
    filename: string;
    url: string;
    primary: boolean;
    hashes?: { sha1?: string };
  }>;
  dependencies?: Array<{
    project_id: string | null;
    version_id: string | null;
    dependency_type: 'required' | 'optional' | 'incompatible' | 'embedded';
  }>;
}

interface ModrinthProjectMetadata {
  title: string;
  license?: {
    id?: string;
    name?: string;
  };
}

const performanceMods = [
  { projectId: 'AANobbMI', purpose: 'Rendering engine and frame pacing' },
  { projectId: 'gvQqBUqZ', purpose: 'World simulation and tick optimizations' },
  { projectId: 'uXXizFIs', purpose: 'Lower memory use' },
  { projectId: 'NNAgCjsB', purpose: 'Skip rendering occluded entities' },
  { projectId: '5ZwdcRci', purpose: 'Immediate-mode rendering optimizations' },
] as const;

async function fetchCompatibleModrinthVersions(projectId: string, mcVersion: string): Promise<ModrinthVersion[]> {
  const query = new URLSearchParams({
    game_versions: JSON.stringify([mcVersion]),
    loaders: JSON.stringify(['fabric']),
  });
  const response = await fetch(
    `https://api.modrinth.com/v2/project/${encodeURIComponent(projectId)}/version?${query}`,
    { headers: { 'User-Agent': 'HTRLauncher/1.0.13' } },
  );
  if (!response.ok) throw new Error(`Could not load compatible mod files (${response.status}).`);
  const versions = await response.json() as ModrinthVersion[];
  return versions.filter((version) =>
    version.game_versions.includes(mcVersion) && version.loaders.includes('fabric'),
  );
}

async function fetchModrinthProjectMetadata(projectId: string): Promise<ModrinthProjectMetadata> {
  const response = await fetch(
    `https://api.modrinth.com/v2/project/${encodeURIComponent(projectId)}`,
    { headers: { 'User-Agent': 'HTRLauncher/1.0.13' } },
  );
  if (!response.ok) throw new Error(`Could not verify project details (${response.status}).`);
  return await response.json() as ModrinthProjectMetadata;
}

async function fetchModrinthVersion(projectId: string, mcVersion: string): Promise<ModrinthVersion> {
  const compatible = await fetchCompatibleModrinthVersions(projectId, mcVersion);
  const [version] = compatible;
  if (!version) throw new Error(`No Fabric-compatible version was found for Minecraft ${mcVersion}.`);
  return version;
}

async function fetchModrinthVersionById(versionId: string): Promise<ModrinthVersion> {
  const response = await fetch(
    `https://api.modrinth.com/v2/version/${encodeURIComponent(versionId)}`,
    { headers: { 'User-Agent': 'HTRLauncher/1.0.13' } },
  );
  if (!response.ok) throw new Error(`Could not load required mod version (${response.status}).`);
  return await response.json() as ModrinthVersion;
}

async function resolveModrinthDependencies(projectId: string, mcVersion: string): Promise<ModrinthVersion[]> {
  const resolved: ModrinthVersion[] = [];
  const visited = new Set<string>();

  const visit = async (version: ModrinthVersion): Promise<void> => {
    if (visited.has(version.project_id)) return;
    visited.add(version.project_id);
    for (const dependency of version.dependencies || []) {
      if (dependency.dependency_type !== 'required') continue;
      const requiredVersion = dependency.version_id
        ? await fetchModrinthVersionById(dependency.version_id)
        : dependency.project_id
          ? await fetchModrinthVersion(dependency.project_id, mcVersion)
          : null;
      if (requiredVersion) await visit(requiredVersion);
    }
    resolved.push(version);
  };

  await visit(await fetchModrinthVersion(projectId, mcVersion));
  return resolved;
}

interface TrackedMod {
  gameDir: string;
  fileName: string;
  name: string;
  provider: 'modrinth' | 'curseforge';
  projectId?: string;
  installedVersion: string;
  latestVersion?: string;
  updateAvailable?: boolean;
}

function getMinecraftVersion(versionId: string): string {
  const prefix = 'fabric-loader-';
  if (!versionId.startsWith(prefix)) return versionId;
  const parts = versionId.slice(prefix.length).split('-');
  return parts.length > 1 ? parts.slice(1).join('-') : versionId;
}

function normalizeModFileName(fileName: string): string {
  return fileName.toLowerCase().replace(/\.temp(?=\.jar$)/, '');
}

type ModResult =
  | { provider: 'modrinth'; project: ModrinthProject }
  | { provider: 'curseforge'; project: CurseForgeMod };

function loadTrackedMods(): TrackedMod[] {
  try {
    const stored: unknown = JSON.parse(localStorage.getItem('tans-launcher-installed-mods') || '[]');
    if (!Array.isArray(stored)) return [];
    return stored.filter((item): item is TrackedMod =>
      !!item &&
      typeof item === 'object' &&
      typeof item.gameDir === 'string' &&
      typeof item.fileName === 'string' &&
      typeof item.name === 'string' &&
      (item.provider === 'modrinth' || item.provider === 'curseforge') &&
      typeof item.installedVersion === 'string',
    );
  } catch {
    return [];
  }
}

export function ModsScreen() {
  const { settings, addLog } = useAppStore();
  const { selectedVersionId, setSelectedVersion } = useVersionStore();
  const { profiles, activeProfileId, updateProfile } = useProfileStore();
  const activeProfile = profiles.find((profile) => profile.id === activeProfileId);
  const mcVersion = selectedVersionId ? getMinecraftVersion(selectedVersionId) : '';
  const [gameDir, setGameDir] = useState('');
  const [installedMods, setInstalledMods] = useState<InstalledMod[]>([]);
  const [isLoadingInstalledMods, setIsLoadingInstalledMods] = useState(true);
  const [installedModsError, setInstalledModsError] = useState<string | null>(null);
  const [query, setQuery] = useState('');
  const [searchError, setSearchError] = useState<string | null>(null);
  const [installedModsQuery, setInstalledModsQuery] = useState('');
  const [installedModsFilter, setInstalledModsFilter] = useState('');
  const [provider, setProvider] = useState<'modrinth' | 'curseforge'>('modrinth');
  const [results, setResults] = useState<ModResult[]>([]);
  const [modrinthInstalledResults, setModrinthInstalledResults] = useState<Record<string, InstalledMod>>({});
  const [checkingInstalledResults, setCheckingInstalledResults] = useState(false);
  const [isSearching, setIsSearching] = useState(false);
  const [installing, setInstalling] = useState<string | null>(null);
  const [trackedMods, setTrackedMods] = useState<TrackedMod[]>(loadTrackedMods);
  const [isDraggingOver, setIsDraggingOver] = useState(false);
  const [togglingMod, setTogglingMod] = useState<string | null>(null);
  const [uninstallingMod, setUninstallingMod] = useState<string | null>(null);
  const [pendingUninstall, setPendingUninstall] = useState<string | null>(null);
  const [uninstallError, setUninstallError] = useState<string | null>(null);
  const [uninstallToast, setUninstallToast] = useState<{ kind: 'success' | 'error'; message: string } | null>(null);
  const [openingModsFolder, setOpeningModsFolder] = useState(false);
  const dropZoneRef = useRef<HTMLDivElement>(null);
  const uninstallTriggerRef = useRef<HTMLButtonElement | null>(null);
  const uninstallCloseButtonRef = useRef<HTMLButtonElement>(null);
  const wasUninstallDialogOpenRef = useRef(false);
  const enabledModCount = installedMods.filter((mod) => mod.enabled).length;
  const selectedIsFabric = selectedVersionId?.startsWith('fabric-loader-') || false;

  useEffect(() => {
    localStorage.setItem('tans-launcher-installed-mods', JSON.stringify(trackedMods));
  }, [trackedMods]);

  useEffect(() => {
    if (!uninstallToast) return;
    const timeout = window.setTimeout(() => setUninstallToast(null), 3600);
    return () => window.clearTimeout(timeout);
  }, [uninstallToast]);

  useEffect(() => {
    if (pendingUninstall) {
      wasUninstallDialogOpenRef.current = true;
      requestAnimationFrame(() => uninstallCloseButtonRef.current?.focus());
    } else if (wasUninstallDialogOpenRef.current) {
      wasUninstallDialogOpenRef.current = false;
      uninstallTriggerRef.current?.focus();
    }
  }, [pendingUninstall]);

  const refreshInstalled = useCallback(async (directory: string) => {
    setIsLoadingInstalledMods(true);
    setInstalledModsError(null);
    try {
      setInstalledMods(await listInstalledMods(directory));
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      setInstalledModsError(message);
      addLog({ level: 'error', message: 'Failed to list installed mods', context: { error: message } });
      showMessage({ title: 'Installed Mods', message: error instanceof Error ? error.message : String(error), kind: 'error' });
    } finally {
      setIsLoadingInstalledMods(false);
    }
  }, [addLog]);

  const retryLoadInstalledMods = async () => {
    if (gameDir) {
      await refreshInstalled(gameDir);
      return;
    }

    setIsLoadingInstalledMods(true);
    setInstalledModsError(null);
    try {
      const directory = activeProfile?.gameDir || settings.game.gameDirectory || await getMinecraftDirectory();
      setGameDir(directory);
      await refreshInstalled(directory);
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      setInstalledModsError(message);
      setIsLoadingInstalledMods(false);
      addLog({ level: 'error', message: 'Failed to locate the game directory for mods', context: { error: message } });
      showMessage({ title: 'Mods', message, kind: 'error' });
    }
  };

  const handleOpenModsFolder = async () => {
    if (!gameDir || openingModsFolder) return;
    setOpeningModsFolder(true);
    try {
      await openModsFolderInExplorer(gameDir);
      addLog({ level: 'info', message: 'Opened mods folder', context: { gameDir } });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not open mods folder', context: { gameDir, error: message } });
      showMessage({ title: 'Could Not Open Mods Folder', message, kind: 'error' });
    } finally {
      setOpeningModsFolder(false);
    }
  };

  const installModrinthTree = async (projectId: string, rootName?: string) => {
    const resolved = await resolveModrinthDependencies(projectId, mcVersion);
    const knownFiles = new Map(
      (await listInstalledMods(gameDir)).map((mod) => [mod.fileName, mod]),
    );

    for (const version of resolved) {
      const file = version.files.find((candidate) => candidate.primary) || version.files[0];
      if (!file) throw new Error(`Mod ${version.name} has no downloadable file.`);

      const tracked = trackedMods.find((mod) =>
        mod.gameDir === gameDir &&
        mod.projectId === version.project_id &&
        installedMods.some((installed) => installed.fileName === mod.fileName),
      );
      if (tracked) {
        const installed = knownFiles.get(tracked.fileName);
        if (installed && !installed.enabled) await setModEnabled(gameDir, tracked.fileName, true);
        continue;
      }

      const existing = knownFiles.get(file.filename);
      if (existing) {
        if (!existing.enabled) await setModEnabled(gameDir, file.filename, true);
      } else {
        await installModFromUrl(gameDir, file.url, file.filename, file.hashes?.sha1);
      }

      knownFiles.set(file.filename, { fileName: file.filename, enabled: true });
      setTrackedMods((current) => [
        ...current.filter((mod) => !(mod.gameDir === gameDir && mod.fileName === file.filename)),
        {
          gameDir,
          fileName: file.filename,
          name: version.project_id === projectId ? rootName || version.name : version.name,
          provider: 'modrinth',
          projectId: version.project_id,
          installedVersion: version.version_number,
        },
      ]);
    }

    await refreshInstalled(gameDir);
  };

  const ensureFabricProfile = useCallback(async (): Promise<string> => {
    if (!selectedVersionId) throw new Error('Select a Minecraft version before installing Fabric.');
    if (selectedVersionId.startsWith('fabric-loader-')) return selectedVersionId;

    const response = await fetch(`https://meta.fabricmc.net/v2/versions/loader/${encodeURIComponent(mcVersion)}`);
    if (!response.ok) throw new Error(`Fabric metadata request failed (${response.status}).`);
    const loaderVersions = await response.json() as Array<{ loader: { version: string; stable: boolean } }>;
    const loader = loaderVersions.find((candidate) => candidate.loader.stable) ?? loaderVersions[0];
    if (!loader) throw new Error(`Fabric does not provide a loader for Minecraft ${mcVersion}.`);

    const fabricVersionId = await installFabricLoader(gameDir, mcVersion, loader.loader.version);
    setSelectedVersion(fabricVersionId);
    if (activeProfileId) updateProfile(activeProfileId, { versionId: fabricVersionId });
    return fabricVersionId;
  }, [activeProfileId, gameDir, mcVersion, selectedVersionId, setSelectedVersion, updateProfile]);

  const handleModEnabledChange = async (fileName: string, enabled: boolean) => {
    if (!gameDir || togglingMod || uninstallingMod || installing !== null) return;
    setTogglingMod(fileName);
    try {
      await setModEnabled(gameDir, fileName, enabled);
      await refreshInstalled(gameDir);
      addLog({ level: 'info', message: `Mod ${enabled ? 'enabled' : 'disabled'}`, context: { fileName, gameDir } });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not change mod state', context: { fileName, error: message } });
      showMessage({ title: 'Mod State Change Failed', message, kind: 'error' });
    } finally {
      setTogglingMod(null);
    }
  };

  const handleUninstallMod = async () => {
    const fileName = pendingUninstall;
    if (!gameDir || !fileName || uninstallingMod || togglingMod || installing !== null) return;
    setUninstallingMod(fileName);
    setUninstallError(null);
    try {
      await uninstallMod(gameDir, fileName);
      setTrackedMods((current) =>
        current.filter((mod) => mod.gameDir !== gameDir || mod.fileName !== fileName),
      );
      setPendingUninstall(null);
      let refreshError: string | null = null;
      try {
        setInstalledMods(await listInstalledMods(gameDir));
        setInstalledModsError(null);
      } catch (error) {
        refreshError = error instanceof Error ? error.message : String(error);
        setInstalledModsError(refreshError);
        addLog({ level: 'warn', message: 'Mod was removed but the installed-mod list could not be refreshed', context: { fileName, error: refreshError } });
      }
      addLog({ level: 'info', message: 'Mod uninstalled', context: { fileName, gameDir } });
      setUninstallToast({
        kind: refreshError ? 'error' : 'success',
        message: refreshError
          ? `Removed ${fileName}, but could not refresh the list: ${refreshError}`
          : `${fileName} was removed from this game directory.`,
      });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not uninstall mod', context: { fileName, error: message } });
      setUninstallError(message);
    } finally {
      setUninstallingMod(null);
    }
  };

  const installDroppedMods = useCallback(async (sourcePaths: string[]) => {
    if (!sourcePaths.length) return;
    if (installing !== null || togglingMod !== null || uninstallingMod !== null) {
      showMessage({ title: 'Mod Installation', message: 'Wait for the current mod operation to finish before adding local files.', kind: 'warning' });
      return;
    }
    if (!gameDir) {
      showMessage({ title: 'Mods', message: 'The active game directory is not available yet.', kind: 'warning' });
      return;
    }

    setInstalling('local');
    try {
      await ensureFabricProfile();
      const filenames = await installLocalMods(gameDir, sourcePaths);
      await refreshInstalled(gameDir);
      addLog({ level: 'info', message: 'Local mods installed', context: { filenames, gameDir } });
      showMessage({
        title: 'Mods Installed',
        message: `Installed ${filenames.length} mod file(s): ${filenames.join(', ')}`,
        kind: 'info',
      });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Local mod installation failed', context: { error: message } });
      showMessage({ title: 'Mod Installation Failed', message, kind: 'error' });
    } finally {
      setInstalling(null);
    }
  }, [addLog, ensureFabricProfile, gameDir, installing, refreshInstalled, togglingMod, uninstallingMod]);

  const isPositionOverDropZone = useCallback((position: { x: number; y: number }) => {
    const bounds = dropZoneRef.current?.getBoundingClientRect();
    if (!bounds) return false;
    const scale = window.devicePixelRatio || 1;
    const x = position.x / scale;
    const y = position.y / scale;
    return x >= bounds.left && x <= bounds.right && y >= bounds.top && y <= bounds.bottom;
  }, []);

  useEffect(() => {
    if (!isTauri()) return;
    let unlisten: (() => void) | undefined;
    let disposed = false;
    void getCurrentWebview().onDragDropEvent((event) => {
      const payload = event.payload;
      if (payload.type === 'enter' || payload.type === 'over') {
        setIsDraggingOver(isPositionOverDropZone(payload.position));
      } else if (payload.type === 'leave') {
        setIsDraggingOver(false);
      } else {
        const droppedOnZone = isPositionOverDropZone(payload.position);
        setIsDraggingOver(false);
        if (droppedOnZone) void installDroppedMods(payload.paths);
      }
    }).then((dispose) => {
      if (disposed) dispose();
      else unlisten = dispose;
    }).catch((error) => {
      addLog({ level: 'error', message: 'Could not enable native mod drag and drop', context: { error } });
      showMessage({ title: 'Mod Drop Zone', message: error instanceof Error ? error.message : String(error), kind: 'error' });
    });
    return () => {
      disposed = true;
      unlisten?.();
      setIsDraggingOver(false);
    };
  }, [addLog, installDroppedMods, isPositionOverDropZone]);

  useEffect(() => {
    let cancelled = false;
    const resolveDirectory = async () => {
      try {
        const directory = activeProfile?.gameDir || settings.game.gameDirectory || await getMinecraftDirectory();
        if (cancelled) return;
        setGameDir(directory);
        await refreshInstalled(directory);
      } catch (error) {
        if (!cancelled) {
          const message = error instanceof Error ? error.message : String(error);
          setInstalledModsError(message);
          setIsLoadingInstalledMods(false);
          addLog({ level: 'error', message: 'Failed to locate the game directory for mods', context: { error: message } });
          showMessage({ title: 'Mods', message: error instanceof Error ? error.message : String(error), kind: 'error' });
        }
      }
    };
    void resolveDirectory();
    return () => { cancelled = true; };
  }, [activeProfile?.gameDir, settings.game.gameDirectory, addLog, refreshInstalled]);

  // [ADDED] Compare tracked Modrinth installs with the newest file compatible with the selected instance.
  useEffect(() => {
    if (!selectedVersionId || !gameDir) return;
    let cancelled = false;
    const tracked = trackedMods.filter((mod) =>
      mod.gameDir === gameDir &&
      mod.provider === 'modrinth' &&
      !!mod.projectId &&
      installedMods.some((installed) => installed.fileName === mod.fileName),
    );
    void Promise.all(tracked.map(async (mod) => {
      try {
        const query = new URLSearchParams({
          game_versions: JSON.stringify([mcVersion]),
          loaders: JSON.stringify(['fabric']),
        });
        const response = await fetch(
          `https://api.modrinth.com/v2/project/${encodeURIComponent(mod.projectId!)}/version?${query}`,
          { headers: { 'User-Agent': 'HTRLauncher/1.0.13' } },
        );
        if (!response.ok) throw new Error(`Modrinth update check failed (${response.status}).`);
        const versions = await response.json() as ModrinthVersion[];
        const latestVersion = versions[0]?.version_number || versions[0]?.name;
        if (!latestVersion || cancelled) return;
        setTrackedMods((current) => current.map((item) =>
          item.gameDir === mod.gameDir && item.fileName === mod.fileName
            ? { ...item, latestVersion, updateAvailable: latestVersion !== item.installedVersion }
            : item,
        ));
      } catch (error) {
        if (!cancelled) {
          addLog({ level: 'warn', message: `Could not check updates for ${mod.name}`, context: { error } });
        }
      }
    }));
    return () => { cancelled = true; };
  }, [selectedVersionId, gameDir, installedMods, addLog]);

  useEffect(() => {
    const modrinthProjects = results.filter(
      (result): result is Extract<ModResult, { provider: 'modrinth' }> => result.provider === 'modrinth',
    );
    if (!gameDir || !mcVersion || installedMods.length === 0 || modrinthProjects.length === 0) {
      setModrinthInstalledResults({});
      setCheckingInstalledResults(false);
      return;
    }

    let cancelled = false;
    let failedChecks = 0;
    setModrinthInstalledResults({});
    setCheckingInstalledResults(true);
    void Promise.all(modrinthProjects.map(async ({ project }) => {
      try {
        const versions = await fetchCompatibleModrinthVersions(project.project_id, mcVersion);
        const compatibleFiles = new Set(
          versions.flatMap((version) => version.files.map((file) => normalizeModFileName(file.filename))),
        );
        const installed = installedMods.find((mod) => compatibleFiles.has(normalizeModFileName(mod.fileName)));
        return installed ? [project.project_id, installed] as const : null;
      } catch {
        failedChecks += 1;
        return null;
      }
    })).then((matches) => {
      if (cancelled) return;
      const entries = matches.filter((match): match is readonly [string, InstalledMod] => match !== null);
      setModrinthInstalledResults(Object.fromEntries(entries));
      if (failedChecks > 0) {
        addLog({
          level: 'warn',
          message: 'Could not verify installed status for some Modrinth results',
          context: { failedChecks },
        });
      }
    }).finally(() => {
      if (!cancelled) setCheckingInstalledResults(false);
    });

    return () => { cancelled = true; };
  }, [results, gameDir, mcVersion, installedMods, addLog]);

  const handleSearch = async () => {
    if (!selectedVersionId) {
      showMessage({ title: 'Version Required', message: 'Select a Minecraft version on the Play page before searching for compatible mods.', kind: 'warning' });
      return;
    }
    if (!query.trim()) return;
    setIsSearching(true);
    setResults([]);
    setSearchError(null);
    try {
      if (provider === 'curseforge') {
        // TODO: Configure CURSEFORGE_API_KEY in the native environment; never embed it in frontend assets.
        const mods = await searchCurseForge(query.trim(), mcVersion, 'fabric');
        setResults(mods.map((project) => ({ provider, project })));
        return;
      }
      const facets = JSON.stringify([['project_type:mod'], [`versions:${mcVersion}`]]);
      const response = await fetch(
        `https://api.modrinth.com/v2/search?query=${encodeURIComponent(query.trim())}&limit=20&facets=${encodeURIComponent(facets)}`,
        { headers: { 'User-Agent': 'HTRLauncher/1.0.13' } },
      );
      if (!response.ok) throw new Error(`Modrinth search failed (${response.status}).`);
      const data = await response.json() as { hits: ModrinthProject[] };
      setResults(data.hits.map((project) => ({ provider, project })));
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      setSearchError(message);
      addLog({ level: 'error', message: 'Mod search failed', context: { provider, error: message } });
      showMessage({ title: 'Mod Search Failed', message, kind: 'error' });
    } finally {
      setIsSearching(false);
    }
  };

  const installMod = async (result: ModResult) => {
    if (!selectedVersionId || installing !== null || togglingMod !== null || uninstallingMod !== null) return;
    const resultId = result.provider === 'modrinth' ? result.project.project_id : String(result.project.id);
    setInstalling(resultId);
    try {
      await ensureFabricProfile();
      if (result.provider === 'modrinth') {
        await installModrinthTree(result.project.project_id, result.project.title);
        addLog({ level: 'info', message: 'Mod and required dependencies installed', context: { name: result.project.title } });
        return;
      }

      const url: string | undefined = result.project.downloadUrl;
      const filename: string | undefined = result.project.fileName;
      if (!url || !filename) {
        throw new Error('CurseForge did not return a direct download. Configure its API key and choose a downloadable file.');
      }
      await installModFromUrl(gameDir, url, filename);
      setTrackedMods((current) => [
        ...current.filter((mod) => !(mod.gameDir === gameDir && mod.fileName === filename)),
        {
          gameDir,
          fileName: filename,
          name: result.project.name,
          provider: 'curseforge',
          installedVersion: 'Unknown',
        },
      ]);
      await refreshInstalled(gameDir);
      addLog({ level: 'info', message: 'Mod installed', context: { provider: 'curseforge', name: result.project.name } });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Mod installation failed', context: { error: message } });
      showMessage({ title: 'Mod Installation Failed', message, kind: 'error' });
    } finally {
      setInstalling(null);
    }
  };

  const installFabric = async () => {
    if (installing !== null || togglingMod !== null || uninstallingMod !== null) return;
    if (!selectedVersionId) {
      showMessage({ title: 'Version Required', message: 'Select a Minecraft version before installing Fabric.', kind: 'warning' });
      return;
    }
    setInstalling('fabric');
    try {
      const fabricVersionId = await ensureFabricProfile();
      showMessage({ title: 'Fabric Installed', message: `Fabric is installed for Minecraft ${mcVersion} and is now selected on the Play page.`, kind: 'info' });
      addLog({ level: 'info', message: 'Fabric installed', context: { fabricVersionId, mcVersion } });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Fabric installation failed', context: { error: message } });
      showMessage({ title: 'Fabric Installation Failed', message, kind: 'error' });
    } finally {
      setInstalling(null);
    }
  };

  const installPerformancePack = async () => {
    if (installing !== null || togglingMod !== null || uninstallingMod !== null) return;
    if (!selectedVersionId || !gameDir) {
      showMessage({
        title: 'Performance Mods',
        message: 'Select a Minecraft version and wait for the game directory to load first.',
        kind: 'warning',
      });
      return;
    }

    setInstalling('performance-pack');
    let installedCount = 0;
    try {
      const checks = await Promise.all(performanceMods.map(async (candidate) => {
        try {
          const [project, versions] = await Promise.all([
            fetchModrinthProjectMetadata(candidate.projectId),
            fetchCompatibleModrinthVersions(candidate.projectId, mcVersion),
          ]);
          if (!project.license?.id || !project.license.name) {
            return { candidate, project, version: null, reason: 'No verifiable license metadata' };
          }
          const version = versions[0];
          return version
            ? { candidate, project, version, reason: null }
            : { candidate, project, version: null, reason: `No Fabric file for Minecraft ${mcVersion}` };
        } catch (error) {
          const reason = error instanceof Error ? error.message : String(error);
          return { candidate, project: null, version: null, reason };
        }
      }));
      const compatible = checks.filter(
        (check): check is typeof checks[number] & { project: ModrinthProjectMetadata; version: ModrinthVersion } =>
          check.project !== null && check.version !== null,
      );
      const skipped = checks.filter((check) => !check.project || !check.version);
      if (!compatible.length) {
        throw new Error(`No licensed performance mods are available for Minecraft ${mcVersion}.`);
      }

      const installList = compatible.map(({ project, version, candidate }) =>
        `• ${project.title} — ${version.version_number} — ${project.license?.name} (${project.license?.id}) — ${candidate.purpose}`,
      );
      const skippedList = skipped.map(({ candidate, reason }) =>
        `• ${candidate.projectId}: ${reason || 'Not available'}`,
      );
      const confirmation = [
        `HTR will download ${compatible.length} compatible mod(s) from Modrinth for Minecraft ${mcVersion}.`,
        '',
        ...installList,
        '',
        'Review each mod’s license before proceeding. Custom licenses may have additional restrictions.',
        ...(skippedList.length ? ['', 'Skipped:', ...skippedList] : []),
        '',
        'Continue?',
      ].join('\n');
      if (!window.confirm(confirmation)) return;

      await ensureFabricProfile();
      for (const { project, candidate } of compatible) {
        await installModrinthTree(candidate.projectId, project.title);
        installedCount += 1;
      }

      addLog({
        level: 'info',
        message: 'Installed compatible performance mods',
        context: { minecraftVersion: mcVersion, installedCount, skippedCount: skipped.length },
      });
      showMessage({
        title: 'Performance Mods Ready',
        message: `Installed ${installedCount} compatible mod(s).${skipped.length ? ` Skipped ${skipped.length} without a compatible file or verifiable license.` : ''}`,
        kind: 'info',
      });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({
        level: 'error',
        message: 'Performance mod pack installation failed',
        context: { minecraftVersion: mcVersion, installedCount, error: message },
      });
      showMessage({
        title: installedCount ? 'Performance Pack Partially Installed' : 'Performance Pack Failed',
        message: installedCount
          ? `${installedCount} mod(s) were installed before an error occurred: ${message}`
          : message,
        kind: 'error',
      });
    } finally {
      setInstalling(null);
    }
  };

  const filteredInstalledMods = installedMods.filter((installed) => {
    if (!installedModsFilter) return true;
    const tracked = trackedMods.find((mod) => mod.gameDir === gameDir && mod.fileName === installed.fileName);
    return `${installed.fileName} ${tracked?.name || ''}`.toLowerCase().includes(installedModsFilter);
  });

  return (
    <div className="max-w-6xl mx-auto space-y-6 animate-in">
      <header className="flex flex-wrap items-end justify-between gap-4 border-b border-border pb-5">
        <div className="min-w-0">
          <h1 className="text-heading font-semibold">Mods</h1>
          <p className="mt-1 text-caption text-text-muted">Find compatible mods or manage files in your active game directory.</p>
          <p className="mt-2 truncate text-caption text-text-subtle">
            {activeProfile?.name || 'No profile selected'} · {selectedVersionId ? mcVersion : 'No Minecraft version selected'}
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            onClick={() => document.getElementById('mod-catalog')?.scrollIntoView({ behavior: 'smooth', block: 'start' })}
            className="btn-secondary"
          >
            <Search className="h-4 w-4" />
            Browse mods
          </button>
          <button
            type="button"
            onClick={() => document.getElementById('installed-mods')?.scrollIntoView({ behavior: 'smooth', block: 'start' })}
            className="btn-secondary"
          >
            Installed · {installedMods.length}
          </button>
        </div>
      </header>

      {enabledModCount > 0 && selectedVersionId && !selectedIsFabric && (
        <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-warning/40 bg-warning/10 p-4">
          <p className="text-small">
            {enabledModCount} enabled mod JAR(s) are in this folder, but {selectedVersionId} is vanilla. They will not load until you use a Fabric profile.
          </p>
          <button onClick={() => void installFabric()} disabled={installing !== null} className="btn-secondary shrink-0">
            {installing === 'fabric' ? <Loader2 className="mr-2 h-4 w-4 animate-spin" /> : <ShieldCheck className="mr-2 h-4 w-4" />}
            Install Fabric
          </button>
        </div>
      )}

      {/* [ADDED] Native Tauri file-drop events copy local JARs into the active instance. */}
      <div
        ref={dropZoneRef}
        role="region"
        aria-label="Install mods by dropping files or folders"
        aria-live="polite"
        className={`rounded-md border border-dashed p-4 text-left transition-colors ${
          isDraggingOver ? 'border-primary bg-primary/5' : 'border-border bg-surface'
        }`}
      >
        <div className="flex items-center gap-3">
          {installing === 'local' ? <Loader2 className="h-5 w-5 shrink-0 animate-spin text-primary" /> : <Download className="h-5 w-5 shrink-0 text-text-muted" />}
          <div className="min-w-0">
            <p className="font-medium">{isDraggingOver ? 'Drop to install mods' : 'Add local mods'}</p>
            <p className="mt-1 text-caption text-text-muted">Drop JAR files or a mod folder to copy them into this game directory.</p>
          </div>
        </div>
      </div>

      <section id="mod-catalog" className="scroll-mt-6 space-y-4 border-b border-border pb-6">
        <div>
          <h2 className="text-title font-semibold">Find mods</h2>
          <p className="mt-1 text-caption text-text-muted">Search projects compatible with the selected Minecraft version.</p>
        </div>
        <div className="card flex flex-wrap items-center justify-between gap-4 p-4">
          <div className="min-w-0">
            <h3 className="font-medium">Curated performance mods</h3>
            <p className="mt-1 text-caption text-text-muted">
              Checks current Fabric compatibility and license metadata on Modrinth before each install.
              Review license terms in the confirmation prompt.
            </p>
          </div>
          <button
            type="button"
            onClick={() => void installPerformancePack()}
            disabled={!gameDir || !selectedVersionId || installing !== null || togglingMod !== null || uninstallingMod !== null}
            className="btn-secondary shrink-0"
          >
            {installing === 'performance-pack'
              ? <Loader2 className="mr-2 h-4 w-4 animate-spin" />
              : <ShieldCheck className="mr-2 h-4 w-4" />}
            {installing === 'performance-pack' ? 'Checking compatibility…' : 'Review and install'}
          </button>
        </div>
        <div className="flex flex-wrap items-center gap-2" role="group" aria-label="Mod source">
          <button
            type="button"
            aria-pressed={provider === 'modrinth'}
            onClick={() => {
              setProvider('modrinth');
              setResults([]);
              setSearchError(null);
            }}
            className={provider === 'modrinth' ? 'btn-primary' : 'btn-secondary'}
          >
            Modrinth
          </button>
          <button
            type="button"
            aria-pressed={provider === 'curseforge'}
            onClick={() => {
              setProvider('curseforge');
              setResults([]);
              setSearchError(null);
            }}
            className={provider === 'curseforge' ? 'btn-primary' : 'btn-secondary'}
          >
            CurseForge
          </button>
          <button onClick={() => void installFabric()} disabled={!gameDir || !selectedVersionId || installing !== null || togglingMod !== null || uninstallingMod !== null} className="btn-secondary ml-auto">
            {installing === 'fabric' ? <Loader2 className="mr-2 h-4 w-4 animate-spin" /> : <ShieldCheck className="mr-2 h-4 w-4" />}
            Install Fabric
          </button>
        </div>
        {provider === 'curseforge' && (
          <p className="text-caption text-warning">
            CurseForge requires a developer API key. Configure CURSEFORGE_API_KEY in the native launcher environment; no key is embedded in the frontend.
          </p>
        )}
        <form role="search" onSubmit={(event) => { event.preventDefault(); void handleSearch(); }} className="flex flex-wrap gap-2">
          <input value={query} onChange={(event) => setQuery(event.target.value)} className="input flex-1" placeholder="Search mods" aria-label="Search mods" />
          <button type="submit" className="btn-primary" disabled={isSearching || !selectedVersionId || !query.trim()}>
            {isSearching ? <Loader2 className="mr-2 h-4 w-4 animate-spin" /> : <Search className="mr-2 h-4 w-4" />}
            Search
          </button>
        </form>
        {searchError && <p className="text-caption text-danger" role="alert">{searchError}</p>}
      </section>

      <section id="mod-search-results" className="scroll-mt-6 space-y-3">
        <div className="flex items-baseline justify-between gap-3">
          <h2 className="text-title font-semibold">Search results</h2>
          {results.length > 0 && <span className="text-caption text-text-muted">{results.length} found</span>}
        </div>
        {results.map((result) => {
          const id = result.provider === 'modrinth' ? result.project.project_id : String(result.project.id);
          const name = result.provider === 'modrinth' ? result.project.title : result.project.name;
          const description = result.provider === 'modrinth' ? result.project.description : result.project.summary;
          const tracked = result.provider === 'modrinth' && trackedMods.find((mod) =>
            mod.gameDir === gameDir &&
            mod.projectId === result.project.project_id &&
            installedMods.some((installed) => installed.fileName === mod.fileName),
          );
          const installed = tracked
            ? installedMods.find((mod) => mod.fileName === tracked.fileName)
            : result.provider === 'modrinth'
              ? modrinthInstalledResults[result.project.project_id]
              : result.project.fileName
                ? installedMods.find((mod) => normalizeModFileName(mod.fileName) === normalizeModFileName(result.project.fileName!))
                : undefined;
          const checkingInstalledStatus = result.provider === 'modrinth' && checkingInstalledResults && !tracked;
          return (
            <article key={`${result.provider}:${id}`} className="flex items-center gap-4 rounded-lg border border-border p-3">
              {result.provider === 'modrinth' && result.project.icon_url
                ? <img src={result.project.icon_url} alt="" className="h-10 w-10 rounded-lg object-cover" />
                : <ShieldCheck className="h-8 w-8 shrink-0 text-primary" />}
              <div className="min-w-0 flex-1">
                <h3 className="font-medium">{name}</h3>
                <p className="text-caption text-text-muted line-clamp-2">{description}</p>
              </div>
              <button
                onClick={() => void installMod(result)}
                disabled={installing !== null || togglingMod !== null || uninstallingMod !== null || !gameDir || !!installed || checkingInstalledStatus}
                className="btn-secondary shrink-0"
                aria-label={installed ? `${name} is already installed` : `Install ${name}`}
              >
                {installing === id || checkingInstalledStatus
                  ? <Loader2 className="h-4 w-4 animate-spin" />
                  : installed
                    ? <CheckCircle2 className="h-4 w-4 text-primary" />
                    : <Download className="h-4 w-4" />}
                <span className="ml-2">
                  {installing === id
                    ? 'Installing…'
                    : checkingInstalledStatus
                      ? 'Checking…'
                      : installed
                        ? installed.enabled ? 'Installed' : 'Installed · disabled'
                        : 'Install'}
                </span>
              </button>
            </article>
          );
        })}
        {isSearching && <p className="text-caption text-text-muted" role="status">Searching {provider === 'modrinth' ? 'Modrinth' : 'CurseForge'}…</p>}
        {!results.length && !isSearching && <p className="text-caption text-text-muted">Search {provider === 'modrinth' ? 'Modrinth' : 'CurseForge'} to see compatible projects.</p>}
      </section>

      <section id="installed-mods" className="scroll-mt-6 space-y-3 border-t border-border pt-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h2 className="text-title font-semibold">Installed Mods</h2>
          <button
            type="button"
            className="btn-secondary flex items-center gap-2"
            disabled={!gameDir || openingModsFolder}
            onClick={() => void handleOpenModsFolder()}
          >
            {openingModsFolder
              ? <Loader2 className="h-4 w-4 animate-spin" />
              : <FolderOpen className="h-4 w-4" />}
            {openingModsFolder ? 'Opening…' : 'Open Mods Folder'}
          </button>
        </div>
        {!installedModsError && !isLoadingInstalledMods && installedMods.length > 0 && (
          <form
            onSubmit={(event) => {
              event.preventDefault();
              setInstalledModsFilter(installedModsQuery.trim().toLowerCase());
            }}
            className="flex gap-2"
          >
            <input
              type="search"
              value={installedModsQuery}
              onChange={(event) => setInstalledModsQuery(event.target.value)}
              className="input flex-1"
              placeholder="Search installed mods"
              aria-label="Search installed mods"
            />
            <button type="submit" className="btn-primary" disabled={!installedModsQuery.trim()}>
              <Search className="mr-2 h-4 w-4" />
              Search
            </button>
            {installedModsFilter && (
              <button
                type="button"
                className="btn-secondary"
                onClick={() => {
                  setInstalledModsQuery('');
                  setInstalledModsFilter('');
                }}
              >
                Clear
              </button>
            )}
          </form>
        )}
        {installedModsError ? (
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-md border border-danger/30 bg-danger-muted p-3" role="alert">
            <p className="min-w-0 flex-1 text-caption text-text">{installedModsError}</p>
            <button
              type="button"
              className="btn-secondary shrink-0"
              disabled={isLoadingInstalledMods}
              onClick={() => void retryLoadInstalledMods()}
            >
              Retry
            </button>
          </div>
        ) : isLoadingInstalledMods ? (
          <p className="text-caption text-text-muted" role="status">Loading installed mods…</p>
        ) : installedMods.length > 0
          ? filteredInstalledMods.length > 0
            ? <ul className="space-y-2">{filteredInstalledMods.map((installed) => {
            const { fileName, enabled } = installed;
            const tracked = trackedMods.find((mod) => mod.gameDir === gameDir && mod.fileName === fileName);
            return (
              <li key={`${fileName}:${enabled}`} className="flex flex-wrap items-center justify-between gap-3 rounded-md border border-border bg-surface px-3 py-3 text-small">
                <div className="min-w-0">
                  <div className="truncate">{tracked?.name || fileName}</div>
                  <div className="mt-1 text-caption text-text-muted">
                    Installed: {tracked?.installedVersion || 'Version unknown'}
                    {tracked?.provider === 'modrinth' && (
                      <> · Latest: {tracked.latestVersion || 'Checking…'} · {tracked.updateAvailable ? 'Update available' : tracked.latestVersion ? 'Up to date' : 'Status unknown'}</>
                    )}
                    {tracked?.provider === 'curseforge' && <> · Update status unavailable from current CurseForge results</>}
                    {tracked?.name && <div className="text-caption text-text-subtle">{fileName}</div>}
                  </div>
                </div>
                <div className="flex shrink-0 items-center gap-3">
                  <label className="flex items-center gap-2 text-caption text-text-muted">
                    <input
                      type="checkbox"
                      checked={enabled}
                      disabled={installing !== null || togglingMod !== null || uninstallingMod !== null || !gameDir}
                      onChange={(event) => void handleModEnabledChange(fileName, event.target.checked)}
                      aria-label={`Enable ${fileName}`}
                      className="h-4 w-4 accent-primary"
                    />
                    Enabled
                  </label>
                  <button
                    type="button"
                    className="btn-secondary flex items-center gap-1.5 px-2 py-1 text-caption"
                    disabled={installing !== null || togglingMod !== null || uninstallingMod !== null || !gameDir}
                    onClick={(event) => {
                      uninstallTriggerRef.current = event.currentTarget;
                      setUninstallError(null);
                      setPendingUninstall(fileName);
                    }}
                    aria-label={`Uninstall ${fileName}`}
                  >
                    {uninstallingMod === fileName
                      ? <Loader2 className="h-3.5 w-3.5 animate-spin" />
                      : <Trash2 className="h-3.5 w-3.5" />}
                    {uninstallingMod === fileName ? 'Uninstalling…' : 'Uninstall'}
                  </button>
                </div>
              </li>
            );
          })}</ul>
            : <p className="text-caption text-text-muted">No installed mods match “{installedModsFilter}”.</p>
          : <p className="text-caption text-text-muted">No mod JARs are installed in this game directory.</p>}
      </section>

      {pendingUninstall && (
        <div
          className="fixed inset-0 z-[70] flex items-center justify-center bg-overlay p-4"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget && !uninstallingMod) setPendingUninstall(null);
          }}
        >
          <section
            role="alertdialog"
            aria-modal="true"
            aria-labelledby="uninstall-mod-title"
            aria-describedby="uninstall-mod-description"
            className="card-elevated w-full max-w-md overflow-hidden animate-in"
            onKeyDown={(event) => {
              trapTabFocus(event);
              if (event.key === 'Escape' && !uninstallingMod) setPendingUninstall(null);
            }}
          >
            <div className="flex items-start gap-4 border-b border-border p-5">
              <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-danger/10 text-danger">
                <Trash2 className="h-5 w-5" />
              </div>
              <div className="min-w-0 flex-1">
                <h2 id="uninstall-mod-title" className="text-title font-semibold">Uninstall mod?</h2>
                <p className="mt-1 break-all text-caption text-text-muted">{pendingUninstall}</p>
              </div>
              <button
                ref={uninstallCloseButtonRef}
                type="button"
                className="btn-icon"
                aria-label="Close uninstall dialog"
                disabled={!!uninstallingMod}
                onClick={() => setPendingUninstall(null)}
              >
                <X className="h-4 w-4" />
              </button>
            </div>
            <div className="space-y-3 p-5">
              <p id="uninstall-mod-description" className="text-small text-text-muted">
                This permanently removes the mod JAR from this instance’s {installedMods.find((mod) => mod.fileName === pendingUninstall)?.enabled ? 'mods' : 'disabled_mods'} folder. It won’t affect your other files.
              </p>
              {uninstallError && (
                <p role="alert" className="flex items-start gap-2 rounded-lg border border-danger/30 bg-danger/10 p-3 text-caption text-danger">
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
                  <span>{uninstallError}</span>
                </p>
              )}
              {uninstallingMod && (
                <p role="status" className="flex items-center gap-2 text-caption text-text-muted">
                  <Loader2 className="h-4 w-4 animate-spin text-primary" />
                  Removing mod…
                </p>
              )}
            </div>
            <div className="flex justify-end gap-2 border-t border-border p-4">
              <button
                type="button"
                className="btn-secondary"
                disabled={!!uninstallingMod}
                onClick={() => setPendingUninstall(null)}
              >
                Cancel
              </button>
              <button
                type="button"
                className="btn-secondary flex items-center gap-2 border-danger/40 text-danger hover:bg-danger/10"
                disabled={!!uninstallingMod}
                onClick={() => void handleUninstallMod()}
              >
                {uninstallingMod
                  ? <Loader2 className="h-4 w-4 animate-spin" />
                  : <Trash2 className="h-4 w-4" />}
                {uninstallingMod ? 'Uninstalling…' : 'Uninstall mod'}
              </button>
            </div>
          </section>
        </div>
      )}

      {uninstallToast && (
        <div
          role={uninstallToast.kind === 'error' ? 'alert' : 'status'}
          className={`fixed bottom-6 right-6 z-[80] flex max-w-md items-start gap-3 rounded-xl border bg-surface p-4 shadow-elevated animate-in ${
            uninstallToast.kind === 'error' ? 'border-danger/40' : 'border-border'
          }`}
        >
          {uninstallToast.kind === 'error'
            ? <AlertCircle className="mt-0.5 h-5 w-5 shrink-0 text-danger" />
            : <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-primary" />}
          <p className="flex-1 text-small text-text">{uninstallToast.message}</p>
          <button type="button" className="btn-icon -mr-2 -mt-2" aria-label="Dismiss notification" onClick={() => setUninstallToast(null)}>
            <X className="h-4 w-4" />
          </button>
        </div>
      )}
    </div>
  );
}
