import { useEffect, useState } from 'react';
import { useAppStore, useAccountStore } from '../stores/appStore';
import { SkinPreview } from '../components/SkinPreview';
import { openExternal, refreshAccount, selectFile, showMessage, uploadMinecraftSkin } from '../tauri-commands';
import { AnchoredSelect } from '../components/AnchoredSelect';
import { MicrosoftMark } from '../components/MicrosoftMark';
import { getMinecraftTextureUrl } from '../lib/minecraftSkin';

const MINECRAFT_SKIN_PAGE = 'https://www.minecraft.net/msaprofile/mygames/editskin';

interface AccountSkin {
  url?: string;
  variant: 'classic' | 'slim';
  capeUrl?: string;
}

interface SessionProfile {
  properties?: Array<{ name: string; value: string }>;
}

interface TextureProfile {
  textures?: {
    SKIN?: { url?: string; metadata?: { model?: 'slim' | 'default' } };
    CAPE?: { url?: string };
  };
}

const skinCache = new Map<string, AccountSkin>();

function decodeTextureProperty(encoded: string): TextureProfile {
  const normalized = encoded.replace(/-/g, '+').replace(/_/g, '/');
  const padded = normalized.padEnd(Math.ceil(normalized.length / 4) * 4, '=');
  const bytes = Uint8Array.from(atob(padded), (character) => character.charCodeAt(0));
  return JSON.parse(new TextDecoder().decode(bytes)) as TextureProfile;
}

function defaultSkinVariant(uuid?: string): 'classic' | 'slim' {
  const lastDigit = uuid?.replace(/-/g, '').slice(-1);
  return lastDigit && /^[0-9a-f]$/i.test(lastDigit) && (Number.parseInt(lastDigit, 16) & 1) === 1
    ? 'slim'
    : 'classic';
}

export function SkinsScreen() {
  const { accounts, activeAccountId, setActiveAccount, updateAccount } = useAccountStore();
  const { addLog, requestAddAccountDialog, setActiveTab } = useAppStore();
  const account = accounts.find((candidate) => candidate.id === activeAccountId);
  const [accountSkin, setAccountSkin] = useState<AccountSkin>();
  const [isLoadingSkin, setIsLoadingSkin] = useState(false);
  const [skinVariant, setSkinVariant] = useState<'classic' | 'slim'>('classic');
  const [isUploadingSkin, setIsUploadingSkin] = useState(false);
  const [uploadMessage, setUploadMessage] = useState('');
  const [uploadError, setUploadError] = useState('');
  const [skinRefreshKey, setSkinRefreshKey] = useState(0);
  const capes = account?.profile?.capes ?? [];
  const selectedUuid = account?.uuid?.replace(/-/g, '');
  const fallbackVariant = defaultSkinVariant(account?.uuid);

  useEffect(() => {
    let cancelled = false;
    setAccountSkin(undefined);
    if (!selectedUuid || !/^[0-9a-f]{32}$/i.test(selectedUuid)) {
      setIsLoadingSkin(false);
      return;
    }

    const cachedSkin = skinCache.get(selectedUuid);
    if (cachedSkin) {
      setAccountSkin(cachedSkin);
      setIsLoadingSkin(false);
      return;
    }

    setIsLoadingSkin(true);
    void (async () => {
      try {
        const response = await fetch(
          `https://sessionserver.mojang.com/session/minecraft/profile/${encodeURIComponent(selectedUuid)}`,
          { cache: 'no-store' },
        );
        if (!response.ok) throw new Error(`Mojang skin lookup failed (${response.status}).`);
        const profile = await response.json() as SessionProfile;
        const textureProperty = profile.properties?.find((property) => property.name === 'textures');
        const textures = textureProperty ? decodeTextureProperty(textureProperty.value).textures : undefined;
        const skin: AccountSkin = {
          url: textures?.SKIN?.url,
          variant: textures?.SKIN?.metadata?.model === 'slim' ? 'slim' : 'classic',
          capeUrl: getMinecraftTextureUrl(textures?.CAPE?.url),
        };
        skinCache.set(selectedUuid, skin);
        if (!cancelled) setAccountSkin(skin);
      } catch (error) {
        if (!cancelled) {
          const message = error instanceof Error ? error.message : String(error);
          addLog({ level: 'warn', message: 'Could not load the account skin; showing the default skin', context: { error: message } });
        }
      } finally {
        if (!cancelled) setIsLoadingSkin(false);
      }
    })();

    return () => { cancelled = true; };
  }, [addLog, selectedUuid, skinRefreshKey]);

  const handleUploadSkin = async () => {
    if (!account || account.type !== 'microsoft') return;
    setIsUploadingSkin(true);
    setUploadMessage('');
    setUploadError('');
    try {
      const filePath = await selectFile({
        title: 'Choose a Minecraft skin PNG',
        filters: [{ name: 'PNG image', extensions: ['png'] }],
      });
      if (!filePath) return;

      const refreshedAccount = await refreshAccount(account);
      updateAccount(account.id, refreshedAccount);
      if (!refreshedAccount.accessToken) {
        throw new Error('The account did not return a Minecraft access token. Sign in again.');
      }
      await uploadMinecraftSkin(refreshedAccount.accessToken, filePath, skinVariant);
      if (selectedUuid) skinCache.delete(selectedUuid);
      setSkinRefreshKey((key) => key + 1);
      setUploadMessage('Skin uploaded to your Minecraft account.');
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      setUploadError(message);
      addLog({ level: 'error', message: 'Could not upload the Minecraft skin', context: { error: message } });
    } finally {
      setIsUploadingSkin(false);
    }
  };

  const handleOpenSkinPage = async () => {
    try {
      await openExternal(MINECRAFT_SKIN_PAGE);
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not open Minecraft skin management', context: { error: message } });
      await showMessage({ title: 'Could Not Open Skin Management', message, kind: 'error' });
    }
  };

  return (
    <div className="mx-auto max-w-5xl space-y-6 animate-in">
      <header className="flex flex-wrap items-end justify-between gap-4 border-b border-border pb-5">
        <div>
          <h1 className="text-heading font-semibold">Skins</h1>
          <p className="mt-1 text-caption text-text-muted">Preview the skin and capes returned for your selected Minecraft account.</p>
        </div>
        {accounts.length > 0 && (
          <label className="w-full max-w-sm space-y-2">
            <span className="label">Minecraft account</span>
            <AnchoredSelect
              id="skins-account"
              label="Minecraft account"
              value={activeAccountId ?? ''}
              onChange={setActiveAccount}
              options={accounts.map((candidate) => ({
                value: candidate.id,
                label: candidate.username,
                ariaLabel: `${candidate.username} · ${candidate.type} account`,
                icon: candidate.type === 'microsoft' ? <MicrosoftMark className="h-4 w-4 shrink-0" /> : undefined,
              }))}
            />
          </label>
        )}
      </header>

      <div className="grid gap-6 md:grid-cols-[minmax(0,1fr)_minmax(0,1.3fr)]">
        <SkinPreview
          playerName={account?.profile?.name ?? account?.username ?? null}
          skinUrl={accountSkin?.url}
          variant={accountSkin?.variant}
          defaultVariant={fallbackVariant}
          isLoadingSkin={isLoadingSkin}
          onAddAccount={() => {
            requestAddAccountDialog();
            setActiveTab('accounts');
          }}
        />

        <section className="card space-y-5 p-5">
          <div>
            <h2 className="text-title font-semibold">Manage your Minecraft skin</h2>
            <p className="mt-2 text-caption text-text-muted">
              Upload a PNG skin to the selected Microsoft account through Minecraft’s official profile service.
            </p>
          </div>
          <button type="button" onClick={() => void handleOpenSkinPage()} className="btn-primary w-fit">
            Open official skin settings
          </button>

          {account?.type === 'microsoft' ? (
            <div className="space-y-3 border-t border-border pt-4">
              <label className="block max-w-xs space-y-2">
                <span className="label">Skin model</span>
                <AnchoredSelect
                  id="skin-upload-model"
                  label="Skin model"
                  value={skinVariant}
                  onChange={(value) => {
                    if (value === 'classic' || value === 'slim') setSkinVariant(value);
                  }}
                  options={[
                    { value: 'classic', label: 'Classic (Steve)' },
                    { value: 'slim', label: 'Slim (Alex)' },
                  ]}
                  disabled={isUploadingSkin}
                />
              </label>
              <button
                type="button"
                onClick={() => void handleUploadSkin()}
                className="btn-secondary"
                disabled={isUploadingSkin}
              >
                {isUploadingSkin ? 'Uploading skin…' : 'Upload skin PNG'}
              </button>
              <p className="text-caption text-text-subtle">
                Use a 64×64 PNG skin (legacy 64×32 skins are also supported; maximum file size 1 MiB).
              </p>
              {uploadMessage && <p role="status" className="text-caption text-success">{uploadMessage}</p>}
              {uploadError && <p role="alert" className="text-caption text-danger">{uploadError}</p>}
            </div>
          ) : (
            <p className="border-t border-border pt-4 text-caption text-text-muted">
              Select a signed-in Microsoft Minecraft account to upload a skin.
            </p>
          )}

          <div className="border-t border-border pt-4">
            <h3 className="font-medium">Capes</h3>
            {!account ? (
              <p className="mt-2 text-caption text-text-muted">Select an account to see its available capes.</p>
            ) : capes.length || accountSkin?.capeUrl ? (
              <ul className="mt-3 space-y-2">
                {accountSkin?.capeUrl && (
                  <li className="flex items-center gap-3 rounded-md border border-primary/40 bg-primary/5 p-3">
                    <img src={accountSkin.capeUrl} alt="" className="h-10 w-10 rounded object-cover" />
                    <span className="font-medium">Equipped cape</span>
                  </li>
                )}
                {capes.map((cape) => (
                  <li key={`${cape.alias}:${cape.url}`} className="rounded-md border border-border bg-surface p-3">
                    <span className="font-medium">{cape.alias}</span>
                    <span className="ml-2 text-caption text-text-subtle">Available on this account</span>
                  </li>
                ))}
              </ul>
            ) : (
              <p className="mt-2 text-caption text-text-muted">
                {account.type === 'offline' ? 'Offline accounts do not have online capes.' : 'No capes were returned for this account.'}
              </p>
            )}
          </div>
        </section>
      </div>
    </div>
  );
}
