import React, { useEffect, useRef, useState } from 'react';
import { useProfileStore } from '../stores/appStore';
import { useVersionStore } from '../stores/appStore';
import { Plus, Trash2, Edit, Copy, Box as Cube, Save, X } from 'lucide-react';
import { useAccountStore } from '../stores/appStore';
import { useAppStore } from '../stores/appStore';
import { AccountsScreen } from './AccountsScreen';
import type { GameProfile } from '../types';
import { trapTabFocus } from '../lib/focus';
import { AnchoredSelect } from '../components/AnchoredSelect';

export function ProfilesScreen() {
  const { activeTab, setActiveTab } = useAppStore();
  const { profiles, activeProfileId, createProfile, updateProfile, deleteProfile, setActiveProfile } = useProfileStore();
  const { versions, manifest } = useVersionStore();
  const { accounts } = useAccountStore();
  const showingAccounts = activeTab === 'accounts';
  const accountNames = new Map(accounts.map((account) => [account.id, account.username]));

  const [editingProfile, setEditingProfile] = useState<GameProfile | null>(null);
  const [showCreateModal, setShowCreateModal] = useState(false);
  const createProfileButtonRef = useRef<HTMLButtonElement>(null);
  const profileNameInputRef = useRef<HTMLInputElement>(null);
  const wasProfileDialogOpenRef = useRef(false);
  const [formData, setFormData] = useState({
    name: '',
    versionId: manifest?.latest.release || '',
    accountId: null as string | null,
    gameDir: '',
    javaArgs: '',
    minMemory: 512,
    maxMemory: 4096,
    resourcePacks: [] as string[],
  });

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (editingProfile) {
      updateProfile(editingProfile.id, {
        name: formData.name,
        versionId: formData.versionId,
        accountId: formData.accountId,
        gameDir: formData.gameDir,
        javaArgs: formData.javaArgs,
        memory: { min: formData.minMemory, max: formData.maxMemory },
        resourcePacks: formData.resourcePacks,
      });
      setEditingProfile(null);
    } else {
      createProfile({
        name: formData.name,
        versionId: formData.versionId,
        accountId: formData.accountId,
        gameDir: formData.gameDir,
        javaArgs: formData.javaArgs,
        memory: { min: formData.minMemory, max: formData.maxMemory },
        resourcePacks: formData.resourcePacks,
        isDefault: false,
      });
    }
    setShowCreateModal(false);
    resetForm();
  };

  const handleEdit = (profile: GameProfile) => {
    setEditingProfile(profile);
    setFormData({
      name: profile.name,
      versionId: profile.versionId,
      accountId: profile.accountId || null,
      gameDir: profile.gameDir,
      javaArgs: profile.javaArgs,
      minMemory: profile.memory.min,
      maxMemory: profile.memory.max,
      resourcePacks: profile.resourcePacks,
    });
    setShowCreateModal(true);
  };

  const handleDelete = (id: string) => {
    if (window.confirm('Are you sure you want to delete this profile?')) {
      deleteProfile(id);
    }
  };

  const handleDuplicate = (profile: GameProfile) => {
    createProfile({
      name: `${profile.name} (Copy)`,
      versionId: profile.versionId,
      accountId: profile.accountId || null,
      gameDir: profile.gameDir,
      javaArgs: profile.javaArgs,
      memory: profile.memory,
      resourcePacks: profile.resourcePacks,
      isDefault: false,
    });
  };

  const resetForm = () => {
    setFormData({
      name: '',
      versionId: manifest?.latest.release || '',
      accountId: null,
      gameDir: '',
      javaArgs: '',
      minMemory: 512,
      maxMemory: 4096,
      resourcePacks: [],
    });
  };

  const handleTabKeyDown = (event: React.KeyboardEvent<HTMLDivElement>) => {
    if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return;
    event.preventDefault();
    const nextTab = showingAccounts ? 'profiles' : 'accounts';
    setActiveTab(nextTab);
    document.getElementById(nextTab === 'profiles' ? 'profiles-tab' : 'accounts-tab')?.focus();
  };

  useEffect(() => {
    if (!showCreateModal) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setShowCreateModal(false);
        setEditingProfile(null);
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    requestAnimationFrame(() => profileNameInputRef.current?.focus());
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [showCreateModal]);

  useEffect(() => {
    if (showCreateModal) {
      wasProfileDialogOpenRef.current = true;
    } else if (wasProfileDialogOpenRef.current) {
      wasProfileDialogOpenRef.current = false;
      createProfileButtonRef.current?.focus();
    }
  }, [showCreateModal]);

  return (
    <div className="max-w-6xl mx-auto space-y-6 animate-in">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-heading font-semibold">Profiles</h1>
          <p className="text-caption text-text-muted">Manage launch settings and Minecraft accounts.</p>
        </div>
        {!showingAccounts && (
          <button
            ref={createProfileButtonRef}
            type="button"
            onClick={() => { resetForm(); setEditingProfile(null); setShowCreateModal(true); }}
            className="btn-primary flex items-center gap-2"
          >
            <Plus className="h-4 w-4" />
            New Profile
          </button>
        )}
      </div>

      <div className="flex gap-6 border-b border-border" role="tablist" aria-label="Profile management" onKeyDown={handleTabKeyDown}>
        <button
          type="button"
          id="profiles-tab"
          role="tab"
          aria-selected={!showingAccounts}
          aria-controls="profiles-panel"
          tabIndex={!showingAccounts ? 0 : -1}
          onClick={() => setActiveTab('profiles')}
          className={`border-b-2 px-1 py-3 text-small font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
            !showingAccounts ? 'border-primary text-text' : 'border-transparent text-text-muted hover:text-text'
          }`}
        >
          Your profiles
        </button>
        <button
          type="button"
          id="accounts-tab"
          role="tab"
          aria-selected={showingAccounts}
          aria-controls="accounts-panel"
          tabIndex={showingAccounts ? 0 : -1}
          onClick={() => setActiveTab('accounts')}
          className={`border-b-2 px-1 py-3 text-small font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
            showingAccounts ? 'border-primary text-text' : 'border-transparent text-text-muted hover:text-text'
          }`}
        >
          Minecraft accounts
        </button>
      </div>

      {showingAccounts ? (
        <div id="accounts-panel" role="tabpanel" aria-labelledby="accounts-tab">
          <AccountsScreen embedded />
        </div>
      ) : (
      <div id="profiles-panel" role="tabpanel" aria-labelledby="profiles-tab" className="space-y-4">
      <div className="flex items-center justify-between gap-3">
        <h2 className="text-small font-medium text-text-muted">{profiles.length} {profiles.length === 1 ? 'profile' : 'profiles'}</h2>
        <span className="text-caption text-text-subtle">{accounts.length} {accounts.length === 1 ? 'account' : 'accounts'}</span>
      </div>

      {profiles.length === 0 ? (
        <div className="glass-surface rounded-lg border-dashed border-border-strong p-10 text-center">
          <Cube className="mx-auto mb-4 h-10 w-10 text-text-subtle" />
          <h2 className="text-title font-semibold mb-2">No profiles yet</h2>
          <p className="text-body text-text-muted mb-6">Create your first profile to start playing</p>
          <button
            type="button"
            onClick={() => { resetForm(); setEditingProfile(null); setShowCreateModal(true); }}
            className="btn-primary"
          >
            <Plus className="h-4 w-4 mr-1" />
            Create Profile
          </button>
        </div>
      ) : (
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4">
          {profiles.map((profile) => (
            <article
              key={profile.id}
              className={`card p-4 ${
                profile.id === activeProfileId ? 'border-primary/50 bg-primary/5' : ''
              }`}
            >
              <div className="space-y-4">
                <div className="mb-4 flex items-start justify-between">
                  <div className="min-w-0">
                    <h3 className="truncate font-semibold" title={profile.name}>{profile.name}</h3>
                    <p className="text-caption text-text-muted">{profile.versionId}</p>
                  </div>
                  <span className={`badge shrink-0 ${profile.id === activeProfileId ? 'badge-success' : profile.isDefault ? 'badge-primary' : 'bg-surface-elevated text-text-muted'}`}>
                    {profile.id === activeProfileId ? 'Active' : profile.isDefault ? 'Default' : 'Profile'}
                  </span>
                </div>

                <div className="grid grid-cols-2 gap-x-4 gap-y-2 border-y border-border py-3 text-caption">
                  <span className="text-text-muted">Memory</span>
                  <span className="text-right font-mono text-text">{profile.memory.min}–{profile.memory.max} MB</span>
                  <span className="text-text-muted">Account</span>
                  <span className="truncate text-right text-text" title={accountNames.get(profile.accountId || '')}>
                    {profile.accountId
                      ? accountNames.get(profile.accountId) || 'Account unavailable'
                      : 'Use active account'}
                  </span>
                  <span className="text-text-muted">Resource packs</span>
                  <span className="text-right text-text">{profile.resourcePacks.length}</span>
                </div>

                <div className="flex items-center gap-2">
                  {profile.id !== activeProfileId && (
                    <button
                      type="button"
                      onClick={() => setActiveProfile(profile.id)}
                      className="btn-secondary flex-1 justify-center"
                    >
                      Use profile
                    </button>
                  )}
                <button
                  type="button"
                  onClick={() => handleEdit(profile)}
                  className="btn-secondary btn-icon"
                  aria-label={`Edit ${profile.name}`}
                  title="Edit profile"
                >
                  <Edit className="h-4 w-4" />
                </button>
                <button
                  type="button"
                  onClick={() => handleDuplicate(profile)}
                  className="btn-secondary btn-icon"
                  aria-label={`Duplicate ${profile.name}`}
                  title="Duplicate profile"
                >
                  <Copy className="h-4 w-4" />
                </button>
                {!profile.isDefault && (
                  <button
                    type="button"
                    onClick={() => handleDelete(profile.id)}
                    className="btn-secondary btn-icon text-danger hover:bg-danger/10"
                    aria-label={`Delete ${profile.name}`}
                    title="Delete profile"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                )}
              </div>
              </div>
            </article>
          ))}
        </div>
      )}
      </div>
      )}

      {!showingAccounts && showCreateModal && (
        <div
          className="fixed inset-0 z-[var(--z-modal)] flex items-center justify-center bg-overlay p-4"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget) {
              setShowCreateModal(false);
              setEditingProfile(null);
            }
          }}
        >
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby="profile-dialog-title"
            className="glass-surface-strong w-full max-w-2xl max-h-[90vh] overflow-y-auto rounded-lg shadow-elevated animate-in"
            onKeyDown={trapTabFocus}
          >
            <div className="p-5 flex items-center justify-between">
              <h2 id="profile-dialog-title" className="text-title font-semibold">{editingProfile ? 'Edit profile' : 'New profile'}</h2>
              <button type="button" onClick={() => { setShowCreateModal(false); setEditingProfile(null); }} className="btn-icon" aria-label="Close dialog">
                <X className="h-5 w-5" />
              </button>
            </div>
            <form onSubmit={handleSubmit} className="p-5 space-y-4">
              <div className="space-y-2">
                <label htmlFor="profile-name" className="label">Profile name</label>
                <input
                  id="profile-name"
                  ref={profileNameInputRef}
                  type="text"
                  value={formData.name}
                  onChange={(e) => setFormData({ ...formData, name: e.target.value })}
                  placeholder="My Profile"
                  className="input"
                  required
                />
              </div>

              <div className="space-y-2">
                <label htmlFor="profile-version" className="label">Version</label>
                <AnchoredSelect
                  id="profile-version"
                  label="Profile version"
                  value={formData.versionId}
                  onChange={(versionId) => setFormData({ ...formData, versionId })}
                  options={[
                    ...(manifest ? [
                      { value: manifest.latest.release, label: `Latest Release (${manifest.latest.release})` },
                      { value: manifest.latest.snapshot, label: `Latest Snapshot (${manifest.latest.snapshot})` },
                    ] : []),
                    ...versions
                      .filter((version) => !manifest || (version.id !== manifest.latest.release && version.id !== manifest.latest.snapshot))
                      .map((version) => ({ value: version.id, label: `${version.id} (${version.type})` })),
                  ]}
                />
              </div>

              <div className="space-y-2">
                <label htmlFor="profile-account" className="label">Account</label>
                <AnchoredSelect
                  id="profile-account"
                  label="Profile account"
                  value={formData.accountId || ''}
                  onChange={(accountId) => setFormData({ ...formData, accountId: accountId || null })}
                  options={[
                    { value: '', label: 'Use active account' },
                    ...accounts.map((account) => ({ value: account.id, label: `${account.username} (${account.type})` })),
                  ]}
                />
              </div>

              <div className="space-y-2">
                <label htmlFor="profile-game-directory" className="label">Game directory (optional)</label>
                <input
                  id="profile-game-directory"
                  type="text"
                  value={formData.gameDir}
                  onChange={(e) => setFormData({ ...formData, gameDir: e.target.value })}
                  placeholder="Leave empty for default"
                  className="input"
                />
              </div>

              <div className="space-y-2">
                <label htmlFor="profile-jvm-arguments" className="label">JVM arguments (optional)</label>
                <input
                  id="profile-jvm-arguments"
                  type="text"
                  value={formData.javaArgs}
                  onChange={(e) => setFormData({ ...formData, javaArgs: e.target.value })}
                  placeholder="-Xms512M -Xmx4G -XX:+UseG1GC"
                  className="input font-mono text-small"
                />
              </div>

              <div className="grid grid-cols-2 gap-4">
                <div className="space-y-2">
                  <label htmlFor="profile-min-memory" className="label">Minimum memory (MB)</label>
                  <input
                    id="profile-min-memory"
                    type="number"
                    value={formData.minMemory}
                    onChange={(e) => setFormData({ ...formData, minMemory: parseInt(e.target.value) || 512 })}
                    min={256}
                    max={formData.maxMemory}
                    className="input"
                  />
                </div>
                <div className="space-y-2">
                  <label htmlFor="profile-max-memory" className="label">Maximum memory (MB)</label>
                  <input
                    id="profile-max-memory"
                    type="number"
                    value={formData.maxMemory}
                    onChange={(e) => setFormData({ ...formData, maxMemory: parseInt(e.target.value) || 4096 })}
                    min={formData.minMemory}
                    max={16384}
                    className="input"
                  />
                </div>
              </div>

              <div className="flex justify-end gap-3 pt-4 border-t border-border">
                <button type="button" onClick={() => { setShowCreateModal(false); setEditingProfile(null); }} className="btn-secondary">
                  Cancel
                </button>
                <button type="submit" className="btn-primary">
                  <Save className="h-4 w-4 mr-1" />
                  {editingProfile ? 'Save Changes' : 'Create Profile'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}