import { useCallback, useEffect, useState } from 'react';
import {
  Disc3,
  LoaderCircle,
  LogOut,
  Pause,
  Play,
  Search,
  SkipBack,
  SkipForward,
} from 'lucide-react';
import type { SpotifyAccount, SpotifyPlayback, SpotifyTrack } from '../types';
import {
  connectSpotify,
  disconnectSpotify,
  getSpotifyAccount,
  getSpotifyPlayback,
  playSpotifyTrack,
  searchSpotifyTracks,
  spotifyPlayerCommand,
} from '../tauri-commands';
import { useSpotifyPreferencesStore } from '../stores/appStore';

function getErrorMessage(error: unknown): string {
  return error instanceof Error ? error.message : String(error);
}

function formatDuration(milliseconds: number): string {
  const totalSeconds = Math.floor(milliseconds / 1000);
  return `${Math.floor(totalSeconds / 60)}:${String(totalSeconds % 60).padStart(2, '0')}`;
}

export function SpotifyPlayerControls() {
  const clientId = useSpotifyPreferencesStore((state) => state.clientId);
  const setClientId = useSpotifyPreferencesStore((state) => state.setClientId);
  const [account, setAccount] = useState<SpotifyAccount | null>(null);
  const [playback, setPlayback] = useState<SpotifyPlayback | null>(null);
  const [query, setQuery] = useState('');
  const [results, setResults] = useState<SpotifyTrack[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const refreshPlayback = useCallback(async () => {
    if (!clientId || !account) return;
    setPlayback(await getSpotifyPlayback(clientId));
  }, [account, clientId]);

  useEffect(() => {
    let active = true;
    setAccount(null);
    setPlayback(null);
    setError('');
    if (!clientId) return () => { active = false; };

    getSpotifyAccount(clientId)
      .then((connectedAccount) => {
        if (active) setAccount(connectedAccount);
      })
      .catch((cause: unknown) => {
        if (active) setError(getErrorMessage(cause));
      });

    return () => { active = false; };
  }, [clientId]);

  useEffect(() => {
    if (!account) return;
    let active = true;
    const update = async () => {
      try {
        const current = await getSpotifyPlayback(clientId);
        if (active) {
          setPlayback(current);
          setError('');
        }
      } catch (cause) {
        if (active) setError(getErrorMessage(cause));
      }
    };
    void update();
    const interval = window.setInterval(() => void update(), 7000);
    return () => {
      active = false;
      window.clearInterval(interval);
    };
  }, [account, clientId]);

  const runPlaybackCommand = async (
    action: 'play' | 'pause' | 'toggle' | 'next' | 'previous',
  ) => {
    setBusy(true);
    setError('');
    try {
      await spotifyPlayerCommand(clientId, action);
      await refreshPlayback();
    } catch (cause) {
      setError(getErrorMessage(cause));
    } finally {
      setBusy(false);
    }
  };

  const handleConnect = async () => {
    if (!clientId) {
      setError('Enter your Spotify Developer App client ID first.');
      return;
    }
    setBusy(true);
    setError('');
    try {
      setAccount(await connectSpotify(clientId));
    } catch (cause) {
      setError(getErrorMessage(cause));
    } finally {
      setBusy(false);
    }
  };

  const handleDisconnect = async () => {
    setBusy(true);
    setError('');
    try {
      await disconnectSpotify();
      setAccount(null);
      setPlayback(null);
      setResults([]);
    } catch (cause) {
      setError(getErrorMessage(cause));
    } finally {
      setBusy(false);
    }
  };

  const handleSearch = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!query.trim()) {
      setError('Enter a song or artist to search Spotify.');
      return;
    }
    setBusy(true);
    setError('');
    try {
      setResults(await searchSpotifyTracks(clientId, query));
    } catch (cause) {
      setError(getErrorMessage(cause));
    } finally {
      setBusy(false);
    }
  };

  const handlePlayTrack = async (track: SpotifyTrack) => {
    setBusy(true);
    setError('');
    try {
      await playSpotifyTrack(clientId, track.uri);
      await refreshPlayback();
    } catch (cause) {
      setError(getErrorMessage(cause));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-3">
      {!account ? (
        <div className="mx-auto max-w-2xl rounded-xl border border-border bg-surface-elevated p-4">
          <div className="mb-3 flex items-center gap-2 text-body font-semibold">
            <Disc3 className="h-5 w-5 text-primary" />
            Connect Spotify
          </div>
          <label className="mb-1 block text-caption text-text-muted" htmlFor="spotify-client-id">
            Spotify Developer App client ID
          </label>
          <div className="flex gap-2">
            <input
              id="spotify-client-id"
              value={clientId}
              onChange={(event) => setClientId(event.target.value)}
              className="min-w-0 flex-1 rounded-lg border border-border bg-surface px-3 py-2 text-body outline-none focus:border-primary"
              placeholder="Paste your client ID"
              autoComplete="off"
              spellCheck={false}
              disabled={busy}
            />
            <button
              type="button"
              onClick={() => void handleConnect()}
              disabled={busy || !clientId}
              className="btn-primary shrink-0 justify-center gap-2 disabled:opacity-50"
            >
              {busy ? <LoaderCircle className="h-4 w-4 animate-spin" /> : <Disc3 className="h-4 w-4" />}
              Connect
            </button>
          </div>
          <p className="mt-3 text-caption leading-relaxed text-text-muted">
            In your Spotify Developer App settings, register redirect URI{' '}
            <code className="text-primary">http://127.0.0.1/callback</code> (no port). The launcher chooses a free
            local port automatically. If your app is in Development mode, add your Spotify account under Users and Access.
            Spotify Premium is required for playback control. Spotify plays the audio on your active device; this
            launcher and the in-game overlay control it.
          </p>
        </div>
      ) : (
        <>
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-border bg-surface-elevated p-3">
            <div className="min-w-0">
              <p className="text-caption text-text-muted">Connected as {account.displayName}</p>
              <p className="truncate text-body font-semibold">
                {playback?.track
                  ? `${playback.track.name} — ${playback.track.artists.join(', ')}`
                  : 'Nothing is playing'}
              </p>
              <p className="text-caption text-text-subtle">
                {playback?.deviceName ? `Playing on ${playback.deviceName}` : 'Open Spotify on a playback device'}
              </p>
              <p className="text-caption text-text-subtle">
                In game: launch this Fabric 1.21.11 profile from HTR Launcher, then press Right Shift + S.
              </p>
              <p className="text-caption text-text-subtle">
                Playback controls require Spotify Premium and an active device.
              </p>
            </div>
            <div className="flex items-center gap-1">
              <button
                type="button"
                onClick={() => void runPlaybackCommand('previous')}
                disabled={busy}
                className="btn-icon p-2"
                aria-label="Previous Spotify track"
              >
                <SkipBack className="h-4 w-4" />
              </button>
              <button
                type="button"
                onClick={() => void runPlaybackCommand('toggle')}
                disabled={busy}
                className="btn-icon rounded-lg bg-primary p-2 text-bg disabled:opacity-50"
                aria-label={playback?.isPlaying ? 'Pause Spotify' : 'Play Spotify'}
              >
                {busy ? (
                  <LoaderCircle className="h-4 w-4 animate-spin" />
                ) : playback?.isPlaying ? (
                  <Pause className="h-4 w-4" />
                ) : (
                  <Play className="h-4 w-4" />
                )}
              </button>
              <button
                type="button"
                onClick={() => void runPlaybackCommand('next')}
                disabled={busy}
                className="btn-icon p-2"
                aria-label="Next Spotify track"
              >
                <SkipForward className="h-4 w-4" />
              </button>
              <button
                type="button"
                onClick={() => void handleDisconnect()}
                disabled={busy}
                className="btn-icon p-2 text-text-muted hover:text-danger"
                aria-label="Disconnect Spotify"
                title="Disconnect Spotify"
              >
                <LogOut className="h-4 w-4" />
              </button>
            </div>
          </div>

          {error && (
            <p role="alert" className="rounded-lg border border-danger/30 bg-danger/10 px-3 py-2 text-caption text-danger">
              {error}
            </p>
          )}

          <form onSubmit={(event) => void handleSearch(event)} className="flex gap-2">
            <div className="relative min-w-0 flex-1">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-text-subtle" />
              <input
                value={query}
                onChange={(event) => setQuery(event.target.value)}
                className="w-full rounded-lg border border-border bg-surface px-9 py-2 text-body outline-none focus:border-primary"
                placeholder="Search songs or artists"
              />
            </div>
            <button
              type="submit"
              disabled={busy}
              className="btn-secondary justify-center gap-2 disabled:opacity-50"
            >
              <Search className="h-4 w-4" />
              Search
            </button>
          </form>

          {results.length > 0 && (
            <div className="max-h-44 space-y-1 overflow-y-auto">
              {results.map((track) => (
                <div
                  key={track.uri}
                  className="flex items-center gap-3 rounded-lg px-3 py-2 hover:bg-surface-elevated"
                >
                  <Disc3 className="h-4 w-4 shrink-0 text-primary" />
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-body">{track.name}</p>
                    <p className="truncate text-caption text-text-muted">
                      {track.artists.join(', ')} · {track.album}
                    </p>
                  </div>
                  <span className="text-caption text-text-subtle">{formatDuration(track.durationMs)}</span>
                  <button
                    type="button"
                    onClick={() => void handlePlayTrack(track)}
                    disabled={busy}
                    className="btn-icon p-1.5"
                    aria-label={`Play ${track.name}`}
                    title="Play"
                  >
                    <Play className="h-4 w-4" />
                  </button>
                </div>
              ))}
            </div>
          )}
        </>
      )}

      {!account && error && (
        <p role="alert" className="rounded-lg border border-danger/30 bg-danger/10 px-3 py-2 text-caption text-danger">
          {error}
        </p>
      )}
    </div>
  );
}
