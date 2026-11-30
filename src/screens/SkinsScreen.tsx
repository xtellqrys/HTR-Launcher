import { useAppStore, useAccountStore } from '../stores/appStore';
import { SkinPreview } from '../components/SkinPreview';
import { openExternal, showMessage } from '../tauri-commands';

const MINECRAFT_SKIN_PAGE = 'https://www.minecraft.net/msaprofile/mygames/editskin';

export function SkinsScreen() {
  const { accounts, activeAccountId, setActiveAccount } = useAccountStore();
  const { addLog, requestAddAccountDialog, setActiveTab } = useAppStore();
  const account = accounts.find((candidate) => candidate.id === activeAccountId);
  const skin = account?.profile?.skins[0];
  const capes = account?.profile?.capes ?? [];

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
            <select
              value={activeAccountId ?? ''}
              onChange={(event) => setActiveAccount(event.target.value)}
              className="input"
            >
              {accounts.map((candidate) => (
                <option key={candidate.id} value={candidate.id}>
                  {candidate.username} · {candidate.type}
                </option>
              ))}
            </select>
          </label>
        )}
      </header>

      <div className="grid gap-6 md:grid-cols-[minmax(0,1fr)_minmax(0,1.3fr)]">
        <SkinPreview
          playerName={account?.profile?.name ?? account?.username ?? null}
          accountType={account?.type}
          skinUrl={skin?.url}
          variant={skin?.variant}
          onAddAccount={() => {
            requestAddAccountDialog();
            setActiveTab('accounts');
          }}
        />

        <section className="card space-y-5 p-5">
          <div>
            <h2 className="text-title font-semibold">Manage your Minecraft skin</h2>
            <p className="mt-2 text-caption text-text-muted">
              Skin changes are saved by Minecraft’s official profile service. HTR Launcher previews your account’s current skin but does not upload skin files or alter account credentials.
            </p>
          </div>
          <button type="button" onClick={() => void handleOpenSkinPage()} className="btn-primary w-fit">
            Open official skin settings
          </button>

          <div className="border-t border-border pt-4">
            <h3 className="font-medium">Capes</h3>
            {!account ? (
              <p className="mt-2 text-caption text-text-muted">Select an account to see its available capes.</p>
            ) : capes.length ? (
              <ul className="mt-3 space-y-2">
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
