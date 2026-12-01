import { lazy, Suspense, useEffect } from 'react';
import { useAppStore } from '../stores/appStore';
import { Sidebar } from './Sidebar';
import { TopBar } from './TopBar';
import { LaunchLog } from './LaunchLog';
import { MusicPlayer } from './MusicPlayer';
import { AnimatedBackground } from './AnimatedBackground';
import { UpdatePrompt } from './UpdatePrompt';
import { OnboardingOverlay } from './OnboardingOverlay';
import { isTauri } from '@tauri-apps/api/core';
import { listen } from '@tauri-apps/api/event';
import { DESIGN_TOKENS } from '../lib/themes';

const screens = {
  play: lazy(() => import('../screens/PlayScreen').then((module) => ({ default: module.PlayScreen }))),
  profiles: lazy(() => import('../screens/ProfilesScreen').then((module) => ({ default: module.ProfilesScreen }))),
  settings: lazy(() => import('../screens/SettingsScreen').then((module) => ({ default: module.SettingsScreen }))),
  accounts: lazy(() => import('../screens/ProfilesScreen').then((module) => ({ default: module.ProfilesScreen }))),
  textures: lazy(() => import('../screens/TexturesScreen').then((module) => ({ default: module.TexturesScreen }))),
  mods: lazy(() => import('../screens/ModsScreen').then((module) => ({ default: module.ModsScreen }))),
  'find-mods': lazy(() => import('../screens/ModsScreen').then((module) => ({ default: module.FindModsScreen }))),
  skins: lazy(() => import('../screens/SkinsScreen').then((module) => ({ default: module.SkinsScreen }))),
  news: lazy(() => import('../screens/NewsScreen').then((module) => ({ default: module.NewsScreen }))),
  about: lazy(() => import('../screens/AboutScreen').then((module) => ({ default: module.AboutScreen }))),
} as const;

export function AppShell() {
  const { activeTab, settings, onboarding, addLog } = useAppStore();
  const ScreenComponent = screens[activeTab];

  useEffect(() => {
    try {
      localStorage.removeItem('tans-launcher-spotify');
    } catch (error) {
      addLog({
        level: 'warn',
        message: 'Could not remove an obsolete media preference',
        context: { error: error instanceof Error ? error.message : String(error) },
      });
    }
  }, [addLog]);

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
    const root = document.documentElement;
    root.setAttribute('data-theme', settings.theme);
    root.classList.toggle('dark', settings.theme !== 'light');
    root.setAttribute('data-reduce-motion', String(settings.reduceMotion));
    root.setAttribute('data-glass-intensity', settings.glassIntensity);
    root.setAttribute('data-solid-mode', String(settings.solidMode));
    root.setAttribute('data-density', settings.density);
    root.style.setProperty('--ui-scale', String(settings.uiScale / 100));
    root.style.setProperty('--page-gutter', settings.density === 'compact' ? '16px' : '24px');

    const tokens = DESIGN_TOKENS;
    Object.values(tokens.spacing).forEach((value, index) => {
      root.style.setProperty(`--space-${index + 1}`, `${value}px`);
    });
    Object.entries(tokens.typography.sizes).forEach(([name, value]) => {
      const cssName = name.replace(/[A-Z]/g, (letter) => `-${letter.toLowerCase()}`);
      root.style.setProperty(`--font-size-${cssName}`, `calc(${value}px * var(--ui-scale))`);
    });
    Object.entries(tokens.typography.lineHeights).forEach(([name, value]) => {
      const cssName = name.replace(/[A-Z]/g, (letter) => `-${letter.toLowerCase()}`);
      root.style.setProperty(`--line-height-${cssName}`, `${value}px`);
    });
    Object.entries(tokens.radii).forEach(([name, value]) => {
      root.style.setProperty(`--radius-${name}`, `${value}px`);
    });
    root.style.setProperty('--radius-xl', `${tokens.radii.panel}px`);
    root.style.setProperty('--radius-2xl', `${tokens.radii.panel}px`);
    Object.entries(tokens.motion).forEach(([name, value]) => {
      root.style.setProperty(`--motion-${name}`, `${value}ms`);
    });

    const glass = settings.solidMode
      ? { surfaceOpacity: 100, strongSurfaceOpacity: 100, subtleSurfaceOpacity: 100, blurRadius: 0 }
      : settings.glassIntensity === 'low'
        ? { surfaceOpacity: 72, strongSurfaceOpacity: 88, subtleSurfaceOpacity: 52, blurRadius: 12 }
        : settings.glassIntensity === 'high'
          ? { surfaceOpacity: 92, strongSurfaceOpacity: 97, subtleSurfaceOpacity: 78, blurRadius: 24 }
          : tokens.glass;
    root.style.setProperty('--glass-surface-opacity', `${glass.surfaceOpacity}%`);
    root.style.setProperty('--glass-surface-opacity-strong', `${glass.strongSurfaceOpacity}%`);
    root.style.setProperty('--glass-surface-opacity-subtle', `${glass.subtleSurfaceOpacity}%`);
    root.style.setProperty('--glass-blur', `${glass.blurRadius}px`);
    root.style.setProperty('--glass-border-opacity', `${tokens.glass.borderOpacity}%`);
    root.style.setProperty('--glass-highlight-opacity', `${tokens.glass.highlightOpacity}%`);
    root.style.setProperty('--glass-shadow', `0 14px ${tokens.glass.shadowBlur}px -20px rgb(0 0 0 / ${tokens.glass.shadowOpacity / 100})`);
    root.style.setProperty('--shadow-soft', `0 1px 2px rgb(0 0 0 / ${tokens.glass.shadowOpacity / 200})`);
    root.style.setProperty('--shadow-elevated', `0 12px ${tokens.glass.shadowBlur}px -18px rgb(0 0 0 / ${tokens.glass.shadowOpacity / 100})`);

    if (settings.background.type === 'image') {
      // [CHANGED] Keep legacy custom-image settings on the supported theme background.
      useAppStore.getState().updateSettings({ background: { type: 'theme', value: settings.theme } });
    }
  }, [
    settings.theme,
    settings.reduceMotion,
    settings.glassIntensity,
    settings.solidMode,
    settings.background.type,
    settings.density,
    settings.uiScale,
  ]);

  if (onboarding.step !== 'complete') {
    return (
      <div className="app-window-frame relative flex h-full w-full bg-bg" data-maximized="false">
        <AnimatedBackground />
        <OnboardingOverlay />
      </div>
    );
  }

  return (
    <div className="app-window-frame relative flex h-full w-full overflow-hidden" data-maximized="false">
      <AnimatedBackground />
      <div className="relative z-[var(--z-content)] flex h-full w-full overflow-hidden">
        <Sidebar />
        <div className="flex flex-1 flex-col overflow-hidden">
          <TopBar />
          <div className="flex-1 overflow-hidden relative">
            <main id="app-page-scroll" className="app-page-scroll h-full w-full overflow-y-auto" role="main">
              <div key={activeTab} className="min-h-full page-transition">
                <Suspense fallback={<div className="grid min-h-full place-items-center text-caption text-text-muted" role="status">Loading page…</div>}>
                  <ScreenComponent />
                </Suspense>
              </div>
            </main>
            <LaunchLog />
          </div>
          <div className={settings.music.showPlayer ? 'shrink-0' : 'hidden'}>
            <MusicPlayer />
          </div>
        </div>
      </div>
      <UpdatePrompt />
    </div>
  );
}