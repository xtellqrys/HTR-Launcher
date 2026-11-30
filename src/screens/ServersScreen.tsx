import { useState, type FormEvent } from 'react';
import { Play, Plus, Server, Trash2 } from 'lucide-react';
import { useAppStore, useServerStore } from '../stores/appStore';
import type { MinecraftServer } from '../types';

function isValidServerAddress(address: string): boolean {
  if (!address || address.length > 253) return false;
  if (address.includes(':') || (address.startsWith('[') && address.endsWith(']'))) {
    const ipv6 = address.startsWith('[') && address.endsWith(']') ? address.slice(1, -1) : address;
    try {
      return new URL(`http://[${ipv6}]/`).hostname.length > 0;
    } catch {
      return false;
    }
  }
  if (/[^a-zA-Z0-9.-]/.test(address)) return false;
  if (/^[0-9.]+$/.test(address)) {
    const octets = address.split('.');
    return octets.length === 4 && octets.every((octet) => {
      const value = Number(octet);
      return octet.length > 0 && value >= 0 && value <= 255;
    });
  }
  return address.split('.').every((label) =>
    label.length > 0 &&
    label.length <= 63 &&
    /^[a-zA-Z0-9](?:[a-zA-Z0-9-]*[a-zA-Z0-9])?$/.test(label),
  );
}

export function ServersScreen() {
  const { servers, addServer, removeServer, updateServer } = useServerStore();
  const { setActiveTab, setPendingServer, pendingServer, clearPendingServer, addLog } = useAppStore();
  const [name, setName] = useState('');
  const [address, setAddress] = useState('');
  const [port, setPort] = useState('25565');
  const [editingId, setEditingId] = useState<string | null>(null);
  const [formError, setFormError] = useState<string | null>(null);

  const resetForm = () => {
    setName('');
    setAddress('');
    setPort('25565');
    setEditingId(null);
    setFormError(null);
  };

  const handleSave = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const trimmedName = name.trim();
    const trimmedAddress = address.trim();
    const parsedPort = Number(port);
    if (!trimmedName || trimmedName.length > 64) {
      setFormError('Enter a server name between 1 and 64 characters.');
      return;
    }
    if (!isValidServerAddress(trimmedAddress)) {
      setFormError('      Enter a hostname or IP address without a protocol or port.');
      return;
    }
    if (!Number.isInteger(parsedPort) || parsedPort < 1 || parsedPort > 65535) {
      setFormError('Enter a port between 1 and 65535.');
      return;
    }

    if (editingId) {
      updateServer(editingId, { name: trimmedName, address: trimmedAddress, port: parsedPort });
      if (pendingServer?.id === editingId) {
        setPendingServer({ ...pendingServer, name: trimmedName, address: trimmedAddress, port: parsedPort });
      }
      addLog({ level: 'info', message: 'Server bookmark updated', context: { name: trimmedName } });
    } else {
      addServer({ name: trimmedName, address: trimmedAddress, port: parsedPort });
      addLog({ level: 'info', message: 'Server bookmark added', context: { name: trimmedName } });
    }
    resetForm();
  };

  const handleEdit = (server: MinecraftServer) => {
    setEditingId(server.id);
    setName(server.name);
    setAddress(server.address);
    setPort(String(server.port));
    setFormError(null);
  };

  const handleJoin = (server: MinecraftServer) => {
    setPendingServer(server);
    setActiveTab('play');
  };

  const handleRemove = (server: MinecraftServer) => {
    if (!window.confirm(`Remove "${server.name}" from your server list?`)) return;
    removeServer(server.id);
    if (pendingServer?.id === server.id) clearPendingServer();
    addLog({ level: 'info', message: 'Server bookmark removed', context: { name: server.name } });
    if (editingId === server.id) resetForm();
  };

  return (
    <div className="mx-auto max-w-5xl space-y-6 animate-in">
      <header className="flex items-start gap-4 border-b border-border pb-5">
        <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
          <Server className="h-6 w-6" aria-hidden="true" />
        </div>
        <div>
          <h1 className="text-heading font-semibold">Servers</h1>
          <p className="mt-1 text-caption text-text-muted">
            Save Java Edition server addresses and launch directly into a selected server.
          </p>
        </div>
      </header>

      <section className="card space-y-4 p-5">
        <div>
          <h2 className="text-title font-semibold">{editingId ? 'Edit server' : 'Add server'}</h2>
          <p className="mt-1 text-caption text-text-muted">Bookmarks are stored locally in this launcher profile.</p>
        </div>
        <form onSubmit={handleSave} className="grid gap-3 md:grid-cols-[1.2fr_1.5fr_140px_auto]">
          <label className="space-y-2">
            <span className="label">Server name</span>
            <input value={name} onChange={(event) => setName(event.target.value)} className="input" maxLength={64} required />
          </label>
          <label className="space-y-2">
            <span className="label">Address</span>
            <input
              value={address}
              onChange={(event) => setAddress(event.target.value)}
              className="input"
              placeholder="play.example.net or 2001:db8::1"
              autoCapitalize="none"
              spellCheck={false}
              required
            />
          </label>
          <label className="space-y-2">
            <span className="label">Port</span>
            <input
              value={port}
              onChange={(event) => setPort(event.target.value)}
              className="input"
              type="number"
              min={1}
              max={65535}
              required
            />
          </label>
          <div className="flex items-end gap-2">
            <button type="submit" className="btn-primary">
              <Plus className="h-4 w-4" />
              {editingId ? 'Save' : 'Add'}
            </button>
            {editingId && <button type="button" onClick={resetForm} className="btn-secondary">Cancel</button>}
          </div>
        </form>
        {formError && <p className="text-caption text-danger" role="alert">{formError}</p>}
      </section>

      <section className="space-y-3">
        <div className="flex items-baseline justify-between gap-3">
          <h2 className="text-title font-semibold">Saved servers</h2>
          <span className="text-caption text-text-muted">{servers.length} saved</span>
        </div>
        {servers.length === 0 ? (
          <div className="rounded-lg border border-dashed border-border-strong px-5 py-10 text-center">
            <Server className="mx-auto mb-3 h-7 w-7 text-text-subtle" aria-hidden="true" />
            <p className="font-medium">No servers saved yet</p>
            <p className="mt-1 text-caption text-text-muted">Add an address above to create a server bookmark.</p>
          </div>
        ) : (
          <div className="space-y-3">
            {servers.map((server) => (
              <article key={server.id} className="card flex flex-wrap items-center justify-between gap-4 p-4">
                <div className="min-w-0">
                  <h3 className="truncate font-medium">{server.name}</h3>
                  <p className="mt-1 truncate font-mono text-caption text-text-muted">
                    {server.address}:{server.port}
                  </p>
                </div>
                <div className="flex items-center gap-2">
                  <button type="button" onClick={() => handleEdit(server)} className="btn-secondary">Edit</button>
                  <button
                    type="button"
                    onClick={() => handleRemove(server)}
                    className="btn-secondary btn-icon text-danger"
                    aria-label={`Remove ${server.name}`}
                    title="Remove server"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                  <button type="button" onClick={() => handleJoin(server)} className="btn-primary">
                    <Play className="h-4 w-4" />
                    Join
                  </button>
                </div>
              </article>
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
