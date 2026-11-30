import { create } from 'zustand';
import { persist, createJSONStorage } from 'zustand/middleware';
import type { AppSettings, TabId, OnboardingState, LaunchLogEntry, Account, GameVersion, GameProfile, MinecraftServer, TexturePack, MusicTrack } from '../types/index';
import { invokeNative } from '../lib/tauri';
import { normalizeTheme } from '../lib/themes';

interface AppState {
  activeTab: TabId;
  navigationHistory: TabId[];
  navigationIndex: number;
  setActiveTab: (tab: TabId) => void;
  goBack: () => void;
  goForward: () => void;
  addAccountDialogRequested: boolean;
  requestAddAccountDialog: () => void;
  clearAddAccountDialogRequest: () => void;
  isSidebarCollapsed: boolean;
  toggleSidebar: () => void;
  settings: AppSettings;
  updateSettings: (settings: Partial<AppSettings>) => void;
  logs: LaunchLogEntry[];
  addLog: (entry: Omit<LaunchLogEntry, 'id' | 'timestamp'>) => void;
  clearLogs: () => void;
  isLaunchLogExpanded: boolean;
  setLaunchLogExpanded: (expanded: boolean) => void;
  onboarding: OnboardingState;
  setOnboardingStep: (step: OnboardingState['step']) => void;
  completeOnboarding: () => void;
  isLaunching: boolean;
  setIsLaunching: (launching: boolean) => void;
  launchCancelRequested: boolean;
  requestLaunchCancel: () => void;
  clearLaunchCancelRequest: () => void;
  launchProgress: { stage: string; progress: number } | null;
  setLaunchProgress: (progress: { stage: string; progress: number } | null) => void;
  pendingServer: MinecraftServer | null;
  setPendingServer: (server: MinecraftServer) => void;
  clearPendingServer: () => void;
}

const defaultSettings: AppSettings = {
  theme: 'midnight',
  reduceMotion: false,
  newsFeedUrl: '',
  background: { type: 'theme', value: 'midnight' },
  music: {
    enabled: true,
    volume: 0.5,
    trackId: 'default',
    autoPauseOnLaunch: true,
    autoPauseOnHidden: true,
  },
  game: {
    javaPath: '',
    defaultMemory: { min: 512, max: 4096 },
    customJvmArgs: '',
    gameDirectory: '',
    performanceProfile: 'balanced',
  },
  window: { width: 1280, height: 800, isMaximized: false, afterLaunch: 'stay' },
};

const defaultOnboarding: OnboardingState = {
  step: 'welcome',
  completedSteps: [],
};

export const useAppStore = create<AppState>()(
  persist(
    (set) => ({
      activeTab: 'play',
      navigationHistory: ['play'],
      navigationIndex: 0,
      setActiveTab: (tab) => set((state) => {
        if (state.activeTab === tab) return state;
        const history = state.navigationHistory.slice(0, state.navigationIndex + 1);
        history.push(tab);
        return { activeTab: tab, navigationHistory: history, navigationIndex: history.length - 1 };
      }),
      goBack: () => set((state) => {
        if (state.navigationIndex <= 0) return state;
        const navigationIndex = state.navigationIndex - 1;
        return {
          activeTab: state.navigationHistory[navigationIndex],
          navigationIndex,
        };
      }),
      goForward: () => set((state) => {
        if (state.navigationIndex >= state.navigationHistory.length - 1) return state;
        const navigationIndex = state.navigationIndex + 1;
        return {
          activeTab: state.navigationHistory[navigationIndex],
          navigationIndex,
        };
      }),
      // [ADDED] One-shot request used by Play to open the Accounts dialog after navigation.
      addAccountDialogRequested: false,
      requestAddAccountDialog: () => set({ addAccountDialogRequested: true }),
      clearAddAccountDialogRequest: () => set({ addAccountDialogRequested: false }),
      isSidebarCollapsed: true,
      toggleSidebar: () => set((state) => ({ isSidebarCollapsed: !state.isSidebarCollapsed })),
      settings: defaultSettings,
      updateSettings: (newSettings) =>
        set((state) => ({
          settings: { ...state.settings, ...newSettings },
        })),
      logs: [],
      addLog: (entry) =>
        set((state) => ({
          logs: [
            ...state.logs.slice(-999),
            { ...entry, id: crypto.randomUUID(), timestamp: Date.now() },
          ],
        })),
      clearLogs: () => set({ logs: [] }),
      isLaunchLogExpanded: false,
      setLaunchLogExpanded: (expanded) => set({ isLaunchLogExpanded: expanded }),
      onboarding: defaultOnboarding,
      setOnboardingStep: (step) =>
        set((state) => ({
          onboarding: {
            ...state.onboarding,
            step,
            completedSteps: [...new Set([...state.onboarding.completedSteps, state.onboarding.step])],
          },
        })),
      completeOnboarding: () =>
        set({ onboarding: { step: 'complete', completedSteps: ['welcome', 'account', 'version', 'texturePack', 'music'] } }),
      isLaunching: false,
      setIsLaunching: (launching) => set({ isLaunching: launching }),
      launchCancelRequested: false,
      requestLaunchCancel: () => set({ launchCancelRequested: true }),
      clearLaunchCancelRequest: () => set({ launchCancelRequested: false }),
      launchProgress: null,
      setLaunchProgress: (progress) => set({ launchProgress: progress }),
      pendingServer: null,
      setPendingServer: (server) => set({ pendingServer: server }),
      clearPendingServer: () => set({ pendingServer: null }),
    }),
    {
      name: 'tans-launcher-app',
      storage: createJSONStorage(() => localStorage),
      version: 3,
      migrate: (persistedState, version) => {
        const state = persistedState as Partial<AppState>;
        const settings = state.settings;
        return {
          ...state,
          settings: {
            ...defaultSettings,
            ...settings,
            game: {
              ...defaultSettings.game,
              ...settings?.game,
            },
            window: {
              ...defaultSettings.window,
              ...settings?.window,
            },
            theme: normalizeTheme(settings?.theme) ?? defaultSettings.theme,
          },
          isSidebarCollapsed: version === 0 ? true : state.isSidebarCollapsed ?? true,
        } as AppState;
      },
      partialize: (state) => ({
        settings: state.settings,
        onboarding: state.onboarding,
        isSidebarCollapsed: state.isSidebarCollapsed,
      }),
    }
  )
);

interface AccountState {
  accounts: Account[];
  activeAccountId: string | null;
  addAccount: (account: Account) => void;
  removeAccount: (id: string) => void;
  setActiveAccount: (id: string) => void;
  updateAccount: (id: string, data: Partial<Account>) => void;
  refreshAccount: (id: string) => Promise<void>;
}

export const useAccountStore = create<AccountState>()(
  persist(
    (set, get) => ({
      accounts: [],
      activeAccountId: null,
      addAccount: (account) =>
        set((state) => ({
          accounts: [...state.accounts.filter((a) => a.id !== account.id), account],
          activeAccountId: state.activeAccountId || account.id,
        })),
      // [FIXED] Choose the next remaining account rather than retaining the removed active ID.
      removeAccount: (id) =>
        set((state) => ({
          accounts: state.accounts.filter((a) => a.id !== id),
          activeAccountId: state.activeAccountId === id
            ? state.accounts.find((account) => account.id !== id)?.id || null
            : state.activeAccountId,
        })),
      setActiveAccount: (id) => set({ activeAccountId: id }),
      updateAccount: (id, data) =>
        set((state) => ({
          accounts: state.accounts.map((a) => (a.id === id ? { ...a, ...data } : a)),
        })),
      // [FIXED] Propagate refresh errors to the account UI instead of swallowing them.
      refreshAccount: async (id) => {
        const { accounts } = get();
        const account = accounts.find((a) => a.id === id);
        if (!account) throw new Error('Account not found.');
        if (account.type !== 'microsoft') throw new Error('Only Microsoft accounts can refresh an access token.');
        const refreshed = await invokeNative<Account>('refresh_account', { account });
        get().updateAccount(id, refreshed);
      },
    }),
    {
      name: 'tans-launcher-accounts',
      storage: createJSONStorage(() => localStorage),
      partialize: (state) => ({
        accounts: state.accounts.map(({ accessToken, refreshToken, ...rest }) => rest),
        activeAccountId: state.activeAccountId,
      }),
    }
  )
);

interface VersionState {
  versions: GameVersion[];
  manifest: { latest: { release: string; snapshot: string } } | null;
  selectedVersionId: string | null;
  filter: 'all' | 'release' | 'snapshot';
  search: string;
  isLoading: boolean;
  error: string | null;
  fetchVersions: () => Promise<void>;
  setSelectedVersion: (id: string) => void;
  setFilter: (filter: 'all' | 'release' | 'snapshot') => void;
  setSearch: (search: string) => void;
}

export const useVersionStore = create<VersionState>((set) => ({
  versions: [],
  manifest: null,
  selectedVersionId: null,
  filter: 'all',
  search: '',
  isLoading: false,
  error: null,
  fetchVersions: async () => {
    set({ isLoading: true, error: null });
    try {
      const manifest = await invokeNative<{ latest: { release: string; snapshot: string }; versions: GameVersion[] }>('fetch_version_manifest');
      set({ manifest, versions: manifest.versions, isLoading: false });
    } catch (error) {
      set({ error: error instanceof Error ? error.message : 'Failed to fetch versions', isLoading: false });
    }
  },
  setSelectedVersion: (id) => set({ selectedVersionId: id }),
  setFilter: (filter) => set({ filter }),
  setSearch: (search) => set({ search }),
}));

interface ProfileState {
  profiles: GameProfile[];
  activeProfileId: string | null;
  createProfile: (profile: Omit<GameProfile, 'id' | 'createdAt' | 'updatedAt'>) => GameProfile;
  updateProfile: (id: string, data: Partial<GameProfile>) => void;
  deleteProfile: (id: string) => void;
  setActiveProfile: (id: string) => void;
}

export const useProfileStore = create<ProfileState>()(
  persist(
    (set) => ({
      profiles: [],
      activeProfileId: null,
      createProfile: (profile) => {
        const newProfile: GameProfile = {
          ...profile,
          id: crypto.randomUUID(),
          createdAt: Date.now(),
          updatedAt: Date.now(),
        };
        set((state) => ({
          profiles: [...state.profiles, newProfile],
          activeProfileId: state.profiles.length === 0 ? newProfile.id : state.activeProfileId,
        }));
        return newProfile;
      },
      updateProfile: (id, data) =>
        set((state) => ({
          profiles: state.profiles.map((p) =>
            p.id === id ? { ...p, ...data, updatedAt: Date.now() } : p
          ),
        })),
      deleteProfile: (id) =>
        set((state) => ({
          profiles: state.profiles.filter((p) => p.id !== id),
          activeProfileId: state.activeProfileId === id ? state.profiles[0]?.id || null : state.activeProfileId,
        })),
      setActiveProfile: (id) => set({ activeProfileId: id }),
    }),
    {
      name: 'tans-launcher-profiles',
      storage: createJSONStorage(() => localStorage),
    }
  )
);

interface ServerState {
  servers: MinecraftServer[];
  addServer: (server: Omit<MinecraftServer, 'id'>) => MinecraftServer;
  removeServer: (id: string) => void;
  updateServer: (id: string, updates: Partial<Omit<MinecraftServer, 'id'>>) => void;
}

export const useServerStore = create<ServerState>()(
  persist(
    (set) => ({
      servers: [],
      addServer: (server) => {
        const newServer = { ...server, id: crypto.randomUUID() };
        set((state) => ({ servers: [...state.servers, newServer] }));
        return newServer;
      },
      removeServer: (id) => set((state) => ({
        servers: state.servers.filter((server) => server.id !== id),
      })),
      updateServer: (id, updates) => set((state) => ({
        servers: state.servers.map((server) => server.id === id ? { ...server, ...updates } : server),
      })),
    }),
    {
      name: 'tans-launcher-servers',
      storage: createJSONStorage(() => localStorage),
    }
  )
);

interface TexturePackState {
  packs: TexturePack[];
  addPack: (pack: Omit<TexturePack, 'id'>) => TexturePack;
  removePack: (id: string) => void;
  togglePack: (id: string) => void;
  validatePack: (id: string) => Promise<void>;
}

export const useTexturePackStore = create<TexturePackState>()(
  persist(
    (set, get) => ({
      packs: [],
      addPack: (pack) => {
        const newPack: TexturePack = { ...pack, id: crypto.randomUUID() };
        set((state) => ({ packs: [...state.packs, newPack] }));
        return newPack;
      },
      removePack: (id) => set((state) => ({ packs: state.packs.filter((p) => p.id !== id) })),
      togglePack: (id) =>
        set((state) => ({
          packs: state.packs.map((p) => (p.id === id ? { ...p, isEnabled: !p.isEnabled } : p)),
        })),
      validatePack: async (id) => {
        try {
          const result = await invokeNative<{ isValid: boolean; packFormat: number; name: string; description: string; icon?: string }>(
            'validate_texture_pack',
            { path: get().packs.find((p) => p.id === id)?.path }
          );
          set((state) => ({
            packs: state.packs.map((p) =>
              p.id === id ? { ...p, ...result } : p
            ),
          }));
        } catch (error) {
          set((state) => ({
            packs: state.packs.map((p) =>
              p.id === id ? { ...p, isValid: false } : p
            ),
          }));
        }
      },
    }),
    {
      name: 'tans-launcher-texture-packs',
      storage: createJSONStorage(() => localStorage),
    }
  )
);

interface MusicState {
  tracks: MusicTrack[];
  currentTrackId: string | null;
  isPlaying: boolean;
  volume: number;
  isMuted: boolean;
  addTrack: (track: Omit<MusicTrack, 'id'>) => MusicTrack;
  removeTrack: (id: string) => void;
  setCurrentTrack: (id: string) => void;
  resetCurrentTrack: () => void;
  setPlaying: (playing: boolean) => void;
  setVolume: (volume: number) => void;
  setMuted: (muted: boolean) => void;
}

export const useMusicStore = create<MusicState>()(
  persist(
    (set, get) => ({
      tracks: [],
      currentTrackId: null,
      isPlaying: false,
      volume: 0.5,
      isMuted: false,
      addTrack: (track) => {
        const newTrack: MusicTrack = { ...track, id: crypto.randomUUID() };
        set((state) => ({ tracks: [...state.tracks, newTrack] }));
        if (!get().currentTrackId) {
          set({ currentTrackId: newTrack.id });
        }
        return newTrack;
      },
      removeTrack: (id) =>
        set((state) => ({
          tracks: state.tracks.filter((t) => t.id !== id),
          currentTrackId: state.currentTrackId === id ? state.tracks[0]?.id || null : state.currentTrackId,
        })),
      setCurrentTrack: (id) => set({ currentTrackId: id, isPlaying: true }),
      // [FIX] Reset custom music selection and stop playback when onboarding uses the default option.
      resetCurrentTrack: () => set({ currentTrackId: null, isPlaying: false }),
      setPlaying: (isPlaying) => set({ isPlaying }),
      setVolume: (volume) => set({ volume: Math.max(0, Math.min(1, volume)) }),
      setMuted: (isMuted) => set({ isMuted }),
    }),
    {
      name: 'tans-launcher-music',
      storage: createJSONStorage(() => localStorage),
      partialize: (state) => ({
        tracks: state.tracks,
        currentTrackId: state.currentTrackId,
        volume: state.volume,
        isMuted: state.isMuted,
      }),
    }
  )
);

interface SpotifyPreferencesState {
  clientId: string;
  setClientId: (clientId: string) => void;
}

export const useSpotifyPreferencesStore = create<SpotifyPreferencesState>()(
  persist(
    (set) => ({
      clientId: '',
      setClientId: (clientId) => set({ clientId: clientId.trim() }),
    }),
    {
      name: 'tans-launcher-spotify',
      storage: createJSONStorage(() => localStorage),
      partialize: (state) => ({ clientId: state.clientId }),
    },
  ),
);