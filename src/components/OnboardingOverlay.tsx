import { useState, useEffect, useCallback, useRef } from 'react';
import { MicrosoftMark } from './MicrosoftMark';
import { useAppStore } from '../stores/appStore';
import { useAccountStore } from '../stores/appStore';
import { useVersionStore } from '../stores/appStore';
import { useTexturePackStore } from '../stores/appStore';
import { useMusicStore } from '../stores/appStore';
import { Play, UserPlus, ArrowRight, ArrowLeft, Check, Loader2, FolderOpen, Music, Image, Settings, CheckCircle, ChevronDown, Search } from 'lucide-react';
import { authenticateMicrosoft, authenticateOffline, validateTexturePack, selectDirectory, selectFile } from '../tauri-commands';
import { themeOptions } from '../lib/themes';
import { AnchoredPopover } from './AnchoredPopover';

const steps = [
  { id: 'welcome', title: 'Welcome', description: 'Let\'s set up HTR Launcher for the best experience', icon: Play },
  // [CHANGED] Mojang's legacy password login is retired; Microsoft is the supported online sign-in.
  { id: 'account', title: 'Account', description: 'Sign in with Microsoft or create a local offline profile', icon: UserPlus },
  { id: 'version', title: 'Version', description: 'Choose your Minecraft version to play', icon: Settings },
  { id: 'texturePack', title: 'Texture Pack', description: 'Add your custom texture pack (optional)', icon: Image },
  { id: 'music', title: 'Background Music', description: 'Set up background music for the launcher', icon: Music },
  { id: 'theme', title: 'Theme', description: 'Choose the launcher appearance', icon: Settings },
  { id: 'finish', title: 'Ready', description: 'Review your setup', icon: CheckCircle },
] as const;

export function OnboardingOverlay() {
  const { onboarding, settings, updateSettings, setOnboardingStep, completeOnboarding, addLog } = useAppStore();
  const { addAccount, accounts, activeAccountId, setActiveAccount } = useAccountStore();
  const { fetchVersions, versions, manifest, selectedVersionId, setSelectedVersion, isLoading: versionsLoading, error: versionsError } = useVersionStore();
  const { addPack, packs } = useTexturePackStore();
  const { addTrack, tracks, setCurrentTrack, resetCurrentTrack, currentTrackId } = useMusicStore();

  const [currentStepIndex, setCurrentStepIndex] = useState(0);
  const [isProcessing, setIsProcessing] = useState(false);
  const [authenticatingProvider, setAuthenticatingProvider] = useState<'microsoft' | 'offline' | null>(null);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [authSuccess, setAuthSuccess] = useState('');
  const [offlineUsername, setOfflineUsername] = useState('');
  const [texturePackPath, setTexturePackPath] = useState('');
  const [texturePackValid, setTexturePackValid] = useState(false);
  const [isVersionPickerOpen, setIsVersionPickerOpen] = useState(false);
  const [versionSearch, setVersionSearch] = useState('');
  const versionPickerRef = useRef<HTMLButtonElement>(null);

  const currentStep = steps[currentStepIndex];
  const isAuthenticating = authenticatingProvider !== null;
  const currentMusicTrack = tracks.find((track) => track.id === currentTrackId);
  const selectedMusicPath = currentMusicTrack && !currentMusicTrack.isDefault ? currentMusicTrack.path : '';
  const hasActiveAccount = !!activeAccountId && accounts.some((account) => account.id === activeAccountId);
  const filteredVersions = versions.filter((version) =>
    version.type === 'release' && version.id.toLowerCase().includes(versionSearch.trim().toLowerCase())
  );
  const canAdvance = currentStep.id === 'account'
    ? hasActiveAccount && !isAuthenticating
    : currentStep.id === 'version'
      ? !!selectedVersionId && versions.some((version) => version.id === selectedVersionId)
      : true;

  // [FIXED] Load the Mojang version list before the onboarding version selector is opened.
  useEffect(() => {
    if (!versions.length && !versionsLoading && !versionsError) void fetchVersions();
  }, [versions.length, versionsLoading, versionsError, fetchVersions]);

  useEffect(() => {
    const stepIndex = steps.findIndex(s => s.id === onboarding.step);
    if (stepIndex !== -1) {
      setCurrentStepIndex(stepIndex);
    }
  }, [onboarding.step]);

  useEffect(() => {
    setIsVersionPickerOpen(false);
  }, [currentStepIndex]);

  const completeOnboardingFlow = useCallback(async () => {
    setIsProcessing(true);
    try {
      if (accounts.length > 0 && !accounts.find(a => a.isActive)) {
        setActiveAccount(accounts[0].id);
      }

      if (!selectedVersionId && manifest) {
        setSelectedVersion(manifest.latest.release);
      }

      addLog({ level: 'info', message: 'Onboarding completed successfully' });
      completeOnboarding();
    } catch (error) {
      addLog({ level: 'error', message: 'Failed to complete onboarding', context: { error } });
    } finally {
      setIsProcessing(false);
    }
  }, [accounts, addLog, completeOnboarding, manifest, selectedVersionId, setActiveAccount, setSelectedVersion]);

  const handleNext = useCallback(async () => {
    if (!canAdvance || isProcessing) return;
    if (currentStepIndex >= steps.length - 1) {
      await completeOnboardingFlow();
      return;
    }

    const nextStep = steps[currentStepIndex + 1];
    setOnboardingStep(nextStep.id);
    setCurrentStepIndex(currentStepIndex + 1);
  }, [canAdvance, isProcessing, currentStepIndex, setOnboardingStep, completeOnboardingFlow]);

  const handleBack = useCallback(() => {
    if (currentStepIndex > 0) {
      const prevStep = steps[currentStepIndex - 1];
      setOnboardingStep(prevStep.id);
      setCurrentStepIndex(currentStepIndex - 1);
    }
  }, [currentStepIndex, setOnboardingStep]);

  // [FIX] Step 2 Microsoft login uses the native PKCE flow and reports the actual provider error.
  const handleMicrosoftAuth = async () => {
    setAuthenticatingProvider('microsoft');
    setErrors({});
    setAuthSuccess('');
    try {
      const account = await authenticateMicrosoft();
      addAccount(account);
      setActiveAccount(account.id);
      setAuthSuccess(`Signed in as ${account.username}. You can continue to the next step.`);
      addLog({ level: 'info', message: `Signed in as ${account.username} (Microsoft)` });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      setErrors({ microsoft: message });
      addLog({ level: 'error', message: 'Microsoft sign-in failed', context: { error: message } });
    } finally {
      setAuthenticatingProvider(null);
    }
  };

  const handleOfflineAuth = async () => {
    if (!offlineUsername.trim()) {
      setErrors({ offline: 'Please enter a username' });
      return;
    }
    setAuthenticatingProvider('offline');
    setErrors({});
    setAuthSuccess('');
    try {
      const account = await authenticateOffline(offlineUsername.trim());
      addAccount(account);
      setActiveAccount(account.id);
      setAuthSuccess(`Offline profile "${account.username}" is ready. You can continue to the next step.`);
      addLog({ level: 'info', message: `Signed in as ${account.username} (Offline)` });
    } catch (error) {
      const message = error instanceof Error ? error.message : 'Offline authentication failed';
      setErrors({ offline: message });
      addLog({ level: 'error', message: 'Offline auth failed', context: { error } });
    } finally {
      setAuthenticatingProvider(null);
    }
  };

  const handleValidateTexturePack = async (path: string) => {
    try {
      const result = await validateTexturePack(path);
      if (result.isValid) {
        if (!packs.some((pack) => pack.path === path)) {
          addPack({
            name: result.name,
            description: result.description,
            path,
            isZip: path.toLowerCase().endsWith('.zip'),
            packFormat: result.packFormat,
            isValid: true,
            isEnabled: true,
            icon: result.icon,
          });
        }
        setTexturePackValid(true);
        addLog({ level: 'info', message: `Texture pack validated: ${result.name}` });
      } else {
        setTexturePackValid(false);
        setErrors({ texturePack: 'Invalid texture pack: select a ZIP or a folder containing pack.mcmeta.' });
      }
    } catch (error) {
      setTexturePackValid(false);
      setErrors({ texturePack: error instanceof Error ? error.message : 'Failed to validate the selected texture pack.' });
      addLog({ level: 'error', message: 'Texture pack validation failed', context: { error } });
    }
  };

  // [FIX] Step 4 texture pack buttons open native ZIP and folder pickers.
  const handleBrowseTexturePack = async (directory: boolean) => {
    try {
      const path = directory
        ? await selectDirectory('Select Texture Pack Folder')
        : await selectFile({
          title: 'Select Texture Pack ZIP',
          filters: [{ name: 'Texture Pack', extensions: ['zip'] }],
        });
      if (!path) return;
      setTexturePackPath(path);
      setTexturePackValid(false);
      setErrors({});
      await handleValidateTexturePack(path);
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      setTexturePackValid(false);
      setErrors({ texturePack: message });
      addLog({ level: 'error', message: 'Could not open texture pack picker', context: { error: message } });
    }
  };

  const handleBrowseMusic = async () => {
    try {
      const path = await selectFile({
        title: 'Select Music File',
        filters: [{ name: 'Audio', extensions: ['mp3', 'ogg', 'wav', 'flac', 'm4a'] }],
      });
      if (!path) return;
      const name = path.split(/[\\/]/).pop() || 'Custom Track';
      const track = addTrack({ name, path, isDefault: false });
      setCurrentTrack(track.id);
      addLog({ level: 'info', message: `Added music track: ${name}` });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      setErrors({ music: message });
      addLog({ level: 'error', message: 'Could not open music picker', context: { error: message } });
    }
  };

  const renderStep = () => {
    switch (currentStep.id) {
      case 'welcome':
        return (
          <div className="text-center space-y-8">
            <img
              src="/tan-launcher-logo.svg"
              alt=""
              aria-hidden="true"
              className="mx-auto h-20 w-20 rounded-2xl shadow-lg shadow-primary/20"
            />
            <div>
              <h2 className="text-display font-bold gradient-text">HTR Launcher</h2>
              <p className="mt-2 text-body text-text-muted">A premium Minecraft launcher built for you</p>
            </div>
            <div className="grid grid-cols-2 gap-4 text-center">
              {['Microsoft', 'Offline'].map((type) => (
                <div key={type} className="card p-4">
                  <div className="font-medium">{type}</div>
                  <div className="text-caption text-text-muted">Auth support</div>
                </div>
              ))}
            </div>
          </div>
        );

      case 'account':
        return (
          <div className="space-y-6">
            <div className="space-y-4">
              <button
                onClick={handleMicrosoftAuth}
                disabled={isProcessing || isAuthenticating}
                className="btn-primary w-full justify-center gap-3 py-4"
              >
                <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-blue-600">
                  <MicrosoftMark className="h-5 w-5" />
                </div>
                <span>{authenticatingProvider === 'microsoft' ? 'Waiting for Microsoft sign-in...' : 'Continue with Microsoft'}</span>
                {authenticatingProvider === 'microsoft' && <Loader2 className="h-5 w-5 animate-spin" />}
              </button>
              {errors.microsoft && <p className="text-caption text-danger">{errors.microsoft}</p>}
              {authSuccess && <p className="text-caption text-success" role="status">{authSuccess}</p>}

              <div className="relative">
                <div className="absolute inset-0 flex items-center">
                  <div className="w-full border-t border-border" />
                </div>
                <div className="relative flex justify-center text-caption text-text-subtle">
                  <span className="bg-bg px-2">or</span>
                </div>
              </div>

              <div className="space-y-3">
                <label className="label">Offline Username</label>
                <input
                  type="text"
                  value={offlineUsername}
                  onChange={(e) => { setOfflineUsername(e.target.value); setErrors({}); setAuthSuccess(''); }}
                  placeholder="Enter your username"
                  className={`input ${errors.offline ? 'input-error' : ''}`}
                  disabled={isProcessing || isAuthenticating}
                />
                {errors.offline && <p className="text-caption text-danger">{errors.offline}</p>}
                <button
                  onClick={handleOfflineAuth}
                  disabled={isProcessing || isAuthenticating || !offlineUsername.trim()}
                  className="btn-secondary w-full justify-center"
                >
                  {authenticatingProvider === 'offline' ? 'Adding account...' : 'Play Offline'}
                </button>
              </div>
            </div>

            {accounts.length > 0 && (
              <div className="pt-4 border-t border-border">
                <p className="text-caption text-text-muted mb-3">Signed in accounts:</p>
                <div className="space-y-2">
                  {accounts.map((account) => (
                    <div key={account.id} className="flex items-center justify-between p-2 rounded-lg bg-surface-elevated">
                      <div className="flex items-center gap-2">
                        <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-primary/20 text-primary">
                          {account.type === 'microsoft' ? (
                            <MicrosoftMark className="h-4 w-4" />
                          ) : (
                            <UserPlus className="h-4 w-4" />
                          )}
                        </div>
                        <span className="font-medium">{account.username}</span>
                      </div>
                      {account.type === 'microsoft' ? (
                        <MicrosoftMark className="h-4 w-4" />
                      ) : (
                        <span className="badge-primary text-xs capitalize">{account.type}</span>
                      )}
                    </div>
                  ))}
                </div>
              </div>
            )}
          </div>
        );

      case 'version':
        return (
          <div className="space-y-6">
            {/* [FIX] Step 3 uses an interactive searchable release picker with retryable manifest errors. */}
            <div className="space-y-3">
              <label className="label">Minecraft Version</label>
              <div className="relative">
                <button
                  type="button"
                  ref={versionPickerRef}
                  onClick={() => setIsVersionPickerOpen((open) => !open)}
                  aria-haspopup="listbox"
                  aria-expanded={isVersionPickerOpen}
                  aria-controls="onboarding-version-popover"
                  className="input flex w-full items-center justify-between text-left"
                >
                  <span>{selectedVersionId || 'Select a version...'}</span>
                  <ChevronDown className={`h-4 w-4 transition-transform ${isVersionPickerOpen ? 'rotate-180' : ''}`} />
                </button>

                <AnchoredPopover
                  id="onboarding-version-popover"
                  label="Choose a Minecraft release"
                  anchor={versionPickerRef.current}
                  open={isVersionPickerOpen}
                  onClose={() => setIsVersionPickerOpen(false)}
                  width={420}
                  className="p-3"
                >
                    <div className="relative">
                      <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-text-subtle" />
                      <input
                        type="search"
                        value={versionSearch}
                        onChange={(event) => setVersionSearch(event.target.value)}
                        placeholder="Search releases (e.g. 1.21.11)"
                        aria-label="Search Minecraft releases"
                        className="input pl-9"
                      />
                    </div>

                    {versionsLoading && (
                      <div className="flex items-center gap-2 py-4 text-small text-text-muted" role="status">
                        <Loader2 className="h-4 w-4 animate-spin" /> Loading Mojang versions...
                      </div>
                    )}
                    {versionsError && (
                      <div className="mt-3 rounded-lg border border-danger/30 bg-danger/10 p-3" role="alert">
                        <p className="text-caption text-danger">{versionsError}</p>
                        <button type="button" onClick={() => void fetchVersions()} className="btn-secondary mt-2 text-small">
                          Retry
                        </button>
                      </div>
                    )}
                    {!versionsLoading && !versionsError && (
                      <div id="onboarding-version-list" role="listbox" aria-label="Minecraft releases" className="mt-2 max-h-60 overflow-y-auto">
                        {filteredVersions.map((version) => (
                          <button
                            key={version.id}
                            type="button"
                            data-popover-item="true"
                            role="option"
                            aria-selected={selectedVersionId === version.id}
                            onClick={() => {
                              setSelectedVersion(version.id);
                              setIsVersionPickerOpen(false);
                              setVersionSearch('');
                            }}
                            className={`flex w-full items-center justify-between rounded-lg px-3 py-2 text-left text-small transition-colors ${
                              selectedVersionId === version.id ? 'bg-primary/15 text-primary' : 'hover:bg-surface-elevated'
                            }`}
                          >
                            <span className="font-mono">{version.id}</span>
                            {selectedVersionId === version.id && <CheckCircle className="h-4 w-4" />}
                          </button>
                        ))}
                        {filteredVersions.length === 0 && (
                          <p className="py-4 text-center text-caption text-text-muted">No releases match that search.</p>
                        )}
                      </div>
                    )}
                </AnchoredPopover>
              </div>
            </div>

            {selectedVersionId && (
              <div className="card p-4">
                <p className="font-medium">Selected: {selectedVersionId}</p>
                <p className="text-caption text-text-muted">Game files are downloaded and verified when you first launch this version.</p>
              </div>
            )}
          </div>
        );

      case 'texturePack':
        return (
          <div className="space-y-6">
            <div className="space-y-3">
              <label className="label">Texture Pack</label>
              <div className="relative">
                <input
                  type="text"
                  value={texturePackPath}
                  placeholder="Path to texture pack (zip or folder with pack.mcmeta)"
                  className={`input ${texturePackValid ? 'border-success' : errors.texturePack ? 'input-error' : ''}`}
                  readOnly
                />
              </div>
              <div className="flex gap-2">
                <button
                  type="button"
                  onClick={() => void handleBrowseTexturePack(false)}
                  disabled={isProcessing}
                  className="btn-secondary flex-1 justify-center text-small"
                >
                  <FolderOpen className="mr-1 h-4 w-4" />
                  Browse ZIP
                </button>
                <button
                  type="button"
                  onClick={() => void handleBrowseTexturePack(true)}
                  disabled={isProcessing}
                  className="btn-secondary flex-1 justify-center text-small"
                >
                  <FolderOpen className="mr-1 h-4 w-4" />
                  Browse Folder
                </button>
              </div>
              {errors.texturePack && <p className="text-caption text-danger">{errors.texturePack}</p>}
              {texturePackValid && (
                <p className="text-caption text-success flex items-center gap-1">
                  <CheckCircle className="h-3.5 w-3.5" />
                  Texture pack validated successfully
                </p>
              )}
            </div>

            {packs.length > 0 && (
              <div className="space-y-2">
                <p className="text-caption text-text-muted">Added texture packs:</p>
                {packs.map((pack) => (
                  <div key={pack.id} className="card p-3 flex items-center justify-between">
                    <div className="flex items-center gap-3">
                      <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-primary/20 text-primary">
                        <Image className="h-5 w-5" />
                      </div>
                      <div>
                        <p className="font-medium">{pack.name}</p>
                        <p className="text-caption text-text-muted">{pack.description}</p>
                      </div>
                    </div>
                    <span className={pack.isValid ? 'badge-success' : 'badge-danger'}>
                      {pack.isValid ? 'Valid' : 'Invalid'}
                    </span>
                  </div>
                ))}
              </div>
            )}
          </div>
        );

      case 'music':
        return (
          <div className="space-y-6">
            <div className="space-y-3">
              <label className="label">Background Music</label>
              <div className="flex gap-3">
                <button
                  onClick={() => void handleBrowseMusic()}
                  disabled={isProcessing}
                  className="btn-secondary flex-1 justify-center"
                >
                  <FolderOpen className="h-4 w-4 mr-1" />
                  Browse for Music
                </button>
                <button
                  onClick={resetCurrentTrack}
                  disabled={!selectedMusicPath}
                  className="btn-secondary"
                >
                  <Music className="h-4 w-4 mr-1" />
                  Use Default
                </button>
              </div>
              <p className="truncate text-caption text-text-muted" title={selectedMusicPath || undefined}>
                {selectedMusicPath ? `Selected: ${selectedMusicPath}` : 'No custom music selected'}
              </p>
              {errors.music && <p className="text-caption text-danger">{errors.music}</p>}
            </div>

            {tracks.length > 0 && (
              <div className="space-y-2">
                <p className="text-caption text-text-muted">Available tracks:</p>
                {tracks.map((track) => (
                  <button
                    key={track.id}
                    onClick={() => setCurrentTrack(track.id)}
                    className={`w-full card p-3 flex items-center justify-between text-left ${
                      track.id === currentTrackId ? 'border-primary/30 bg-primary/5' : ''
                    }`}
                  >
                    <div className="flex items-center gap-3">
                      <Music className={`h-5 w-5 ${track.id === currentTrackId ? 'text-primary' : 'text-text-subtle'}`} />
                      <div>
                        <p className="font-medium">{track.name}</p>
                        <p className="text-caption text-text-muted">{track.isDefault ? 'Default track' : 'Custom track'}</p>
                      </div>
                    </div>
                    {track.id === currentTrackId && <Check className="h-5 w-5 text-primary" />}
                  </button>
                ))}
              </div>
            )}

          </div>
        );

      case 'theme':
        return (
          <div className="space-y-4">
            <div>
              <h2 className="text-title font-semibold">Choose your launcher theme</h2>
              <p className="mt-1 text-caption text-text-muted">You can change this any time in Settings.</p>
            </div>
            <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
              {themeOptions.map((theme) => (
                <button
                  key={theme.id}
                  type="button"
                  onClick={() => updateSettings({ theme: theme.id, background: { type: 'theme', value: theme.id } })}
                  aria-pressed={settings.theme === theme.id}
                  className={`card relative p-4 ${settings.theme === theme.id ? 'border-primary bg-primary/5' : ''}`}
                >
                  {settings.theme === theme.id && (
                    <div className="absolute right-2 top-2">
                      <CheckCircle className="h-5 w-5 text-primary" />
                    </div>
                  )}
                  <div className="h-16 rounded-lg" style={{ backgroundImage: theme.preview }} />
                  <span className="mt-2 block text-center">{theme.label}</span>
                </button>
              ))}
            </div>
          </div>
        );

      case 'finish':
        return (
          <div className="space-y-5 text-center">
            <CheckCircle className="mx-auto h-12 w-12 text-success" aria-hidden="true" />
            <div>
              <h2 className="text-title font-semibold">You're ready to play</h2>
              <p className="mt-1 text-caption text-text-muted">Review your choices. Your setup is saved as you go.</p>
            </div>
            <dl className="grid gap-3 text-left sm:grid-cols-2">
              <div className="rounded-lg bg-surface p-3">
                <dt className="text-small text-text-subtle">Account</dt>
                <dd className="mt-1 truncate font-medium">{accounts.find((account) => account.id === activeAccountId)?.username ?? 'Not selected'}</dd>
              </div>
              <div className="rounded-lg bg-surface p-3">
                <dt className="text-small text-text-subtle">Minecraft version</dt>
                <dd className="mt-1 font-medium">{selectedVersionId || 'Latest release'}</dd>
              </div>
              <div className="rounded-lg bg-surface p-3">
                <dt className="text-small text-text-subtle">Theme</dt>
                <dd className="mt-1 font-medium">{themeOptions.find((theme) => theme.id === settings.theme)?.label ?? settings.theme}</dd>
              </div>
              <div className="rounded-lg bg-surface p-3">
                <dt className="text-small text-text-subtle">Optional content</dt>
                <dd className="mt-1 font-medium">{packs.length} texture packs · {tracks.length} music tracks</dd>
              </div>
            </dl>
          </div>
        );

      default:
        return null;
    }
  };

  return (
    <div className="fixed inset-0 z-[var(--z-modal)] flex items-center justify-center bg-bg overflow-auto p-4">
      <div className="w-full max-w-2xl animate-in">
        <div className="card-elevated overflow-hidden">
          <div className="border-b border-border px-6 py-4">
            <div className="flex items-center justify-between mb-4">
              <h1 className="text-heading font-semibold">Setup HTR Launcher</h1>
              <span className="text-caption text-text-muted">
                Step {currentStepIndex + 1} of {steps.length}
              </span>
            </div>
            <div className="flex items-center gap-2 overflow-x-auto pb-2">
              {steps.map((step, index) => (
                <div key={step.id} className="flex items-center gap-2 whitespace-nowrap">
                  <div className={`flex h-8 w-8 items-center justify-center rounded-full text-caption font-medium transition-colors ${
                    index < currentStepIndex ? 'bg-primary text-bg' :
                    index === currentStepIndex ? 'bg-primary/20 text-primary' :
                    'bg-border text-text-subtle'
                  }`}>
                    {index < currentStepIndex ? <Check className="h-4 w-4" /> : <step.icon className="h-4 w-4" />}
                  </div>
                  {index < steps.length - 1 && (
                    <div className={`h-1 w-12 flex-shrink-0 transition-colors ${
                      index < currentStepIndex ? 'bg-primary' : 'bg-border'
                    }`} />
                  )}
                </div>
              ))}
            </div>
          </div>

          <div className="p-6 min-h-[400px]">
            {renderStep()}
          </div>

          <div className="border-t border-border px-6 py-4 flex items-center justify-between">
            <button
              onClick={handleBack}
              disabled={currentStepIndex === 0 || isProcessing}
              className="btn-secondary"
            >
              <ArrowLeft className="h-4 w-4 mr-1" />
              Back
            </button>
            <button
              onClick={handleNext}
              disabled={!canAdvance || isProcessing || isAuthenticating}
              className="btn-primary disabled:cursor-not-allowed disabled:opacity-50"
            >
              {currentStepIndex === steps.length - 1 ? (
                <>
                  <Check className="h-4 w-4 mr-1" />
                  Complete Setup
                </>
              ) : (
                <>
                  Next
                  <ArrowRight className="h-4 w-4 ml-1" />
                </>
              )}
              {isProcessing && <Loader2 className="h-4 w-4 animate-spin ml-1" />}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}