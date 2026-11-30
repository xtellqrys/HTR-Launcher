import { useEffect } from 'react';
import { useAppStore } from '../stores/appStore';
import { Sidebar } from './Sidebar';
import { TopBar } from './TopBar';
import { LaunchLog } from './LaunchLog';
import { MusicPlayer } from './MusicPlayer';
import { PlayScreen } from '../screens/PlayScreen';
import { ProfilesScreen } from '../screens/ProfilesScreen';
import { SettingsScreen } from '../screens/SettingsScreen';
import { TexturesScreen } from '../screens/TexturesScreen';
import { ModsScreen } from '../screens/ModsScreen';
import { AboutScreen } from '../screens/AboutScreen';
import { NewsScreen } from '../screens/NewsScreen';
import { SkinsScreen } from '../screens/SkinsScreen';
import { ServersScreen } from '../screens/ServersScreen';
import { UpdatePrompt } from './UpdatePrompt';
import { OnboardingOverlay } from './OnboardingOverlay';
import { isTauri } from '@tauri-apps/api/core';
import { listen } from '@tauri-apps/api/event';

const screens = {
  play: PlayScreen,
  profiles: ProfilesScreen,
  settings: SettingsScreen,
  accounts: ProfilesScreen,
  textures: TexturesScreen,
  // [ADDED] Render the screen selected by the Mods sidebar item.
  mods: ModsScreen,
  skins: SkinsScreen,
  servers: ServersScreen,
  news: NewsScreen,
  about: AboutScreen,
} as const;

export function AppShell() {
  const { activeTab, settings, onboarding, addLog } = useAppStore();
  const ScreenComponent = screens[activeTab];

  useEffect(() => {
    if (!isTauri()) return;
    let active = true;
    let unlisten: (() => void) | undefined;
    void listen<{ stream: string; message: string }>('htr-game-output', ({ payload }) => {
      if (!payload.message.trim()) return;
      addLog({
        level: payload.stream === 'system' ? 'warn' : payload.stream === 'stderr' ? 'info' : 'debug',
        message: payload.message,
        context: { source: `Minecraft ${payload.stream}` },
      });
    }).then((stopListening) => {
      if (active) unlisten = stopListening;
      else stopListening();
    }).catch((error: unknown) => {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not receive Minecraft log output', context: { error: message } });
    });
    return () => {
      active = false;
      unlisten?.();
    };
  }, [addLog]);

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', settings.theme);
    document.documentElement.classList.toggle('dark', settings.theme !== 'light');
    document.documentElement.setAttribute('data-reduce-motion', String(settings.reduceMotion));
    if (settings.background.type === 'image') {
      // [CHANGED] Keep legacy custom-image settings on the supported theme background.
      useAppStore.getState().updateSettings({ background: { type: 'theme', value: settings.theme } });
    }
  }, [settings.theme, settings.reduceMotion, settings.background.type]);

  const configuredStartColor = settings.background.startColor;
  const configuredEndColor = settings.background.endColor;
  const startColor = configuredStartColor && /^#[0-9a-f]{6}$/i.test(configuredStartColor)
    ? configuredStartColor
    : '#312a43';
  const endColor = configuredEndColor && /^#[0-9a-f]{6}$/i.test(configuredEndColor)
    ? configuredEndColor
    : '#222630';
  const backgroundImage = settings.background.type === 'black'
    ? 'linear-gradient(135deg, #050505, #171717)'
    : settings.background.type === 'custom'
      ? `linear-gradient(135deg, rgba(17, 19, 24, 0.86), rgba(17, 19, 24, 0.86)), linear-gradient(135deg, ${startColor}, ${endColor})`
      : 'linear-gradient(135deg, var(--color-bg), var(--color-surface))';

  if (onboarding.step !== 'complete') {
    return (
      <div className="flex h-full w-full bg-bg">
        <OnboardingOverlay />
      </div>
    );
  }

  return (
    <div className="flex h-full w-full bg-bg overflow-hidden" style={{ backgroundImage }}>
      <Sidebar />
      <div className="flex flex-1 flex-col overflow-hidden">
        <TopBar />
        <div className="flex-1 overflow-hidden relative">
          <main className="h-full w-full overflow-y-auto p-6" role="main">
            <div key={activeTab} className="min-h-full page-transition">
              <ScreenComponent />
            </div>
          </main>
          <LaunchLog />
        </div>
        <MusicPlayer />
      </div>
      <UpdatePrompt />
    </div>
  );
}