import React, { useRef, useEffect, useState } from 'react';
import { useMusicStore } from '../stores/appStore';
import { useAppStore } from '../stores/appStore';
import { Play, Pause, Volume2, VolumeX, Music, Disc3, ChevronUp, ChevronDown, FolderOpen, SkipBack, SkipForward, Trash2 } from 'lucide-react';
import { selectFile } from '../tauri-commands';
import { convertFileSrc, isTauri } from '@tauri-apps/api/core';
import { SpotifyPlayerControls } from './SpotifyPlayerControls';

export function MusicPlayer() {
  const { tracks, currentTrackId, isPlaying, volume, isMuted, setCurrentTrack, setPlaying, setVolume, setMuted, addTrack, removeTrack } = useMusicStore();
  const { settings, addLog } = useAppStore();
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const [currentTime, setCurrentTime] = useState(0);
  const [duration, setDuration] = useState(0);
  const [isExpanded, setIsExpanded] = useState(false);
  const [showVolume, setShowVolume] = useState(false);
  const [hoveredVolume, setHoveredVolume] = useState(false);
  const [source, setSource] = useState<'spotify' | 'local'>('spotify');

  const currentTrack = tracks.find(t => t.id === currentTrackId);

  // [FIXED] Keep one audio instance for the component lifetime; volume changes no longer destroy playback.
  useEffect(() => {
    const audio = new Audio();
    audio.loop = true;
    audioRef.current = audio;
    audio.addEventListener('timeupdate', () => setCurrentTime(audio.currentTime));
    audio.addEventListener('loadedmetadata', () => setDuration(audio.duration));
    audio.addEventListener('ended', () => setPlaying(false));
    audio.addEventListener('error', (event) => {
      addLog({ level: 'error', message: 'Audio playback error', context: { error: event.type } });
      setPlaying(false);
    });

    return () => {
      audio.pause();
      audio.removeAttribute('src');
      audio.load();
      audioRef.current = null;
    };
  }, [addLog, setPlaying]);

  useEffect(() => {
    const audio = audioRef.current;
    if (!audio) return;
    if (!currentTrack) {
      audio.pause();
      audio.removeAttribute('src');
      audio.load();
      setCurrentTime(0);
      setDuration(0);
      return;
    }

    const audioSource = /^https?:\/\//i.test(currentTrack.path) || !isTauri()
      ? currentTrack.path
      : convertFileSrc(currentTrack.path);
    if (audio.src !== audioSource) {
      audio.src = audioSource;
      audio.load();
    }
    if (isPlaying && settings.music.enabled && source === 'local') {
      audio.play().catch((error) => {
        addLog({ level: 'error', message: 'Unable to start music playback', context: { error } });
        setPlaying(false);
      });
    } else {
      audio.pause();
    }
  }, [currentTrack, isPlaying, settings.music.enabled, source, setPlaying, addLog]);

  useEffect(() => {
    if (audioRef.current) {
      audioRef.current.volume = isMuted ? 0 : volume;
    }
  }, [volume, isMuted]);

  useEffect(() => {
    const handleVisibilityChange = () => {
      if (document.hidden && settings.music.autoPauseOnHidden) {
        setPlaying(false);
      }
    };
    document.addEventListener('visibilitychange', handleVisibilityChange);
    return () => document.removeEventListener('visibilitychange', handleVisibilityChange);
  }, [settings.music.autoPauseOnHidden, setPlaying]);

  const formatTime = (time: number) => {
    const mins = Math.floor(time / 60);
    const secs = Math.floor(time % 60);
    return `${mins}:${secs.toString().padStart(2, '0')}`;
  };

  const handleSeek = (e: React.ChangeEvent<HTMLInputElement>) => {
    const time = parseFloat(e.target.value);
    if (audioRef.current) {
      audioRef.current.currentTime = time;
      setCurrentTime(time);
    }
  };

  const handleVolumeChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const vol = parseFloat(e.target.value);
    setVolume(vol);
    setMuted(vol === 0);
  };

  const handleAddTrack = async () => {
    try {
      const path = await selectFile({
        title: 'Select Music File',
        filters: [{ name: 'Audio', extensions: ['mp3', 'ogg', 'wav', 'flac', 'm4a'] }],
      });
      if (path) {
        const name = path.split(/[\\/]/).pop() || 'Unknown Track';
        const track = addTrack({ name, path, isDefault: false });
        if (!currentTrackId) setCurrentTrack(track.id);
      }
    } catch (error) {
      addLog({ level: 'error', message: 'Failed to add music track', context: { error } });
    }
  };

  const selectRelativeTrack = (offset: number) => {
    if (!tracks.length) return;
    const currentIndex = tracks.findIndex((track) => track.id === currentTrackId);
    const startIndex = currentIndex < 0 ? 0 : currentIndex;
    setCurrentTrack(tracks[(startIndex + offset + tracks.length) % tracks.length].id);
  };

  return (
    <div
      className={`w-full shrink-0 border-t border-border bg-surface transition-[height] duration-normal ${
        isExpanded ? 'h-[min(36vh,320px)] min-h-[220px]' : 'h-11'
      } shrink-0`}
      role="region"
      aria-label="Music player"
    >
      <div className="drag-region flex h-11 items-center justify-between gap-3 px-3">
        <div className="drag-region no-drag flex items-center gap-3 min-w-0">
          <button
            type="button"
            onClick={() => setIsExpanded(!isExpanded)}
            className="btn-icon flex-shrink-0 p-1"
            aria-label={isExpanded ? 'Collapse player' : 'Expand player'}
            aria-expanded={isExpanded}
          >
            {isExpanded ? <ChevronUp className="h-4 w-4" /> : <ChevronDown className="h-4 w-4" />}
          </button>

          {source === 'spotify'
            ? <Disc3 className="h-5 w-5 flex-shrink-0 text-primary" />
            : <Music className="h-5 w-5 flex-shrink-0 text-primary" />}

          <div className="flex-1 min-w-0">
            <p className="truncate text-small font-medium">
              {source === 'spotify' ? 'Spotify' : currentTrack?.name || 'No local track selected'}
            </p>
            {source === 'local' && !settings.music.enabled && (
              <p className="text-caption text-text-subtle">Local playback is disabled in Settings.</p>
            )}
            {source === 'local' && currentTrack && (
              <div className="flex items-center gap-2">
                <input
                  type="range"
                  min={0}
                  max={duration || 100}
                  value={currentTime}
                  onChange={handleSeek}
                  className="flex-1 h-1 appearance-none bg-border rounded-full accent-primary"
                  aria-label="Seek"
                />
                <span className="text-caption text-text-subtle font-mono w-16 text-right">
                  {formatTime(currentTime)} / {formatTime(duration)}
                </span>
              </div>
            )}
          </div>
        </div>

        <div className="drag-region no-drag flex shrink-0 items-center gap-1">
          {source === 'local' && <div className="relative">
            <button
              type="button"
              onClick={() => setShowVolume(!showVolume)}
              onMouseEnter={() => setHoveredVolume(true)}
              onMouseLeave={() => setHoveredVolume(false)}
              className="btn-icon p-1"
              aria-label={isMuted ? 'Unmute' : 'Mute'}
            >
              {isMuted || volume === 0 ? <VolumeX className="h-4 w-4" /> : <Volume2 className="h-4 w-4" />}
            </button>

            {(showVolume || hoveredVolume) && (
              <div className="absolute bottom-full right-0 mb-2 flex items-center gap-2 px-3 py-2 bg-surface-elevated border border-border rounded-lg shadow-elevated animate-in">
                <input
                  type="range"
                  min={0}
                  max={1}
                  step={0.05}
                  value={isMuted ? 0 : volume}
                  onChange={handleVolumeChange}
                  className="h-1 w-24 appearance-none bg-border rounded-full accent-primary"
                  aria-label="Volume"
                />
                <span className="text-caption text-text-muted font-mono w-10">
                  {Math.round((isMuted ? 0 : volume) * 100)}%
                </span>
              </div>
            )}
          </div>}

          {source === 'local' && (
            <div className="flex items-center gap-1">
              <button
                type="button"
                onClick={() => selectRelativeTrack(-1)}
                className="btn-icon p-1"
                aria-label="Previous track"
              >
                <SkipBack className="h-4 w-4" />
              </button>
              <button
                type="button"
                onClick={() => setPlaying(!isPlaying)}
                className="btn-icon p-2 bg-primary text-bg rounded-lg"
                aria-label={isPlaying ? 'Pause' : 'Play'}
                disabled={!settings.music.enabled}
              >
                {isPlaying ? <Pause className="h-5 w-5" /> : <Play className="h-5 w-5" />}
              </button>
              <button
                type="button"
                onClick={() => selectRelativeTrack(1)}
                className="btn-icon p-1"
                aria-label="Next track"
              >
                <SkipForward className="h-4 w-4" />
              </button>
              <button type="button" onClick={handleAddTrack} className="btn-icon p-1" aria-label="Add music track">
                <FolderOpen className="h-4 w-4" />
              </button>
            </div>
          )}
        </div>
      </div>

      {isExpanded && (
        <div id="music-player-content" className="h-[calc(100%-44px)] overflow-y-auto px-4 py-2">
          <div
            className="mb-3 flex gap-2 border-b border-border pb-2"
            role="tablist"
            aria-label="Music source"
            onKeyDown={(event) => {
              if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return;
              event.preventDefault();
              const nextSource = source === 'spotify' ? 'local' : 'spotify';
              setSource(nextSource);
              document.getElementById(nextSource === 'spotify' ? 'music-spotify-tab' : 'music-local-tab')?.focus();
            }}
          >
            <button
              type="button"
              id="music-spotify-tab"
              role="tab"
              aria-selected={source === 'spotify'}
              aria-controls="music-source-panel"
              tabIndex={source === 'spotify' ? 0 : -1}
              onClick={() => {
                setPlaying(false);
                setSource('spotify');
              }}
              className={`border-b-2 px-2 py-2 text-caption focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                source === 'spotify' ? 'border-primary text-text' : 'border-transparent text-text-muted hover:text-text'
              }`}
            >
              Spotify
            </button>
            <button
              type="button"
              id="music-local-tab"
              role="tab"
              aria-selected={source === 'local'}
              aria-controls="music-source-panel"
              tabIndex={source === 'local' ? 0 : -1}
              onClick={() => {
                setPlaying(false);
                setSource('local');
              }}
              className={`border-b-2 px-2 py-2 text-caption focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                source === 'local' ? 'border-primary text-text' : 'border-transparent text-text-muted hover:text-text'
              }`}
            >
              Local files
            </button>
          </div>
          <div
            id="music-source-panel"
            role="tabpanel"
            aria-labelledby={source === 'spotify' ? 'music-spotify-tab' : 'music-local-tab'}
          >
          {source === 'spotify' ? <SpotifyPlayerControls /> : (
          <div className="space-y-1">
            {tracks.map((track) => (
              <div
                key={track.id}
                className={`w-full flex items-center gap-3 px-3 py-2 rounded-lg transition-colors text-left ${
                  track.id === currentTrackId
                    ? 'bg-primary/10 border border-primary/30'
                    : 'hover:bg-surface-elevated'
                }`}
              >
                <button onClick={() => setCurrentTrack(track.id)} className="flex flex-1 items-center gap-3 min-w-0 text-left">
                  <Music className={`h-4 w-4 ${track.id === currentTrackId ? 'text-primary' : 'text-text-subtle'}`} />
                  <span className="truncate text-body">{track.name}</span>
                </button>
                {track.isDefault && <span className="badge-primary text-xs">Default</span>}
                <button
                  onClick={(e) => {
                    e.stopPropagation();
                    removeTrack(track.id);
                  }}
                  className="btn-icon p-1 text-text-subtle hover:text-danger"
                  aria-label={`Remove ${track.name}`}
                >
                  <Trash2 className="h-3.5 w-3.5" />
                </button>
              </div>
            ))}
            {tracks.length === 0 && (
              <div className="text-center py-4 text-text-subtle">
                <Music className="mx-auto mb-2 h-8 w-8 text-text-subtle" />
                <p>No local audio files added yet.</p>
                <button type="button" onClick={handleAddTrack} className="btn-secondary mt-3">
                  <FolderOpen className="h-4 w-4" />
                  Add audio file
                </button>
              </div>
            )}
          </div>
          )}
          </div>
        </div>
      )}
    </div>
  );
}