import { useEffect, useState, type CSSProperties } from 'react';
import { UserRound } from 'lucide-react';
import type { Account } from '../types';

const PIXEL_SCALE = 8;

interface SkinPreviewProps {
  playerName: string | null;
  accountType?: Account['type'];
  skinUrl?: string;
  variant?: 'classic' | 'slim';
  onAddAccount: () => void;
}

interface SkinPieceProps {
  skinUrl: string;
  textureHeight: number;
  width: number;
  height: number;
  base: [number, number];
  overlay?: [number, number];
}

function getSecureSkinUrl(value?: string): string | undefined {
  if (!value) return undefined;
  try {
    const url = new URL(value);
    return url.protocol === 'https:' ? url.href : undefined;
  } catch {
    return undefined;
  }
}

function SkinPiece({ skinUrl, textureHeight, width, height, base, overlay }: SkinPieceProps) {
  const layerStyle = (x: number, y: number): CSSProperties => ({
    backgroundImage: `url("${skinUrl}")`,
    backgroundPosition: `-${x * PIXEL_SCALE}px -${y * PIXEL_SCALE}px`,
    backgroundRepeat: 'no-repeat',
    backgroundSize: `${64 * PIXEL_SCALE}px ${textureHeight * PIXEL_SCALE}px`,
    imageRendering: 'pixelated',
  });

  return (
    <div
      aria-hidden="true"
      className="relative shrink-0"
      style={{ width: width * PIXEL_SCALE, height: height * PIXEL_SCALE }}
    >
      <div className="absolute inset-0" style={layerStyle(base[0], base[1])} />
      {overlay && textureHeight >= 64 && (
        <div className="absolute inset-0" style={layerStyle(overlay[0], overlay[1])} />
      )}
    </div>
  );
}

function SkinAvatar({ skinUrl, variant }: { skinUrl: string; variant: 'classic' | 'slim' }) {
  const [textureHeight, setTextureHeight] = useState(64);
  const armWidth = variant === 'slim' ? 3 : 4;

  return (
    <>
      <img
        src={skinUrl}
        alt=""
        aria-hidden="true"
        className="hidden"
        onLoad={(event) => {
          setTextureHeight(event.currentTarget.naturalHeight === 32 ? 32 : 64);
        }}
      />
      <div className="flex flex-col items-center" aria-hidden="true">
        <SkinPiece
          skinUrl={skinUrl}
          textureHeight={textureHeight}
          width={8}
          height={8}
          base={[8, 8]}
          overlay={[40, 8]}
        />
        <div className="flex items-start">
          <SkinPiece
            skinUrl={skinUrl}
            textureHeight={textureHeight}
            width={armWidth}
            height={12}
            base={[44, 20]}
            overlay={[44, 36]}
          />
          <SkinPiece
            skinUrl={skinUrl}
            textureHeight={textureHeight}
            width={8}
            height={12}
            base={[20, 20]}
            overlay={[20, 36]}
          />
          <SkinPiece
            skinUrl={skinUrl}
            textureHeight={textureHeight}
            width={armWidth}
            height={12}
            base={[36, 52]}
            overlay={[52, 52]}
          />
        </div>
        <div className="flex">
          <SkinPiece
            skinUrl={skinUrl}
            textureHeight={textureHeight}
            width={4}
            height={12}
            base={[4, 20]}
            overlay={[4, 36]}
          />
          <SkinPiece
            skinUrl={skinUrl}
            textureHeight={textureHeight}
            width={4}
            height={12}
            base={[20, 52]}
            overlay={[4, 52]}
          />
        </div>
      </div>
    </>
  );
}

export function SkinPreview({ playerName, accountType, skinUrl, variant = 'classic', onAddAccount }: SkinPreviewProps) {
  const secureSkinUrl = getSecureSkinUrl(skinUrl);
  const [loadedSkinUrl, setLoadedSkinUrl] = useState<string>();
  const [failedSkinUrl, setFailedSkinUrl] = useState<string>();

  useEffect(() => {
    setLoadedSkinUrl(undefined);
    setFailedSkinUrl(undefined);
  }, [secureSkinUrl]);

  const skinLoaded = secureSkinUrl !== undefined && loadedSkinUrl === secureSkinUrl;
  const skinFailed = secureSkinUrl !== undefined && failedSkinUrl === secureSkinUrl;
  const emptyStateMessage = !playerName
    ? 'Select or add an account to see a skin preview.'
    : accountType === 'offline'
      ? 'Offline accounts do not provide a Minecraft skin.'
      : skinFailed
        ? 'This skin preview could not be loaded.'
        : 'No skin is available for this account.';

  return (
    <section className="rounded-lg border border-border bg-surface p-4">
      <div className="mb-3 flex items-start justify-between gap-3">
        <div>
          <h2 className="text-title font-semibold">Skin Preview</h2>
          <p className="mt-1 truncate text-caption text-text-muted" title={playerName || 'No account selected'}>
            {playerName || 'No account selected'}
          </p>
        </div>
        {skinLoaded && <span className="badge shrink-0">{variant}</span>}
      </div>

      <div className="flex min-h-[190px] items-center justify-center overflow-hidden rounded-md border border-border bg-surface-elevated px-4 py-5">
        {skinLoaded && secureSkinUrl ? (
          <SkinAvatar skinUrl={secureSkinUrl} variant={variant} />
        ) : (
          <div className="flex max-w-[220px] flex-col items-center gap-3 text-center" role="status">
            <div className="flex h-12 w-12 items-center justify-center rounded-full border border-border-strong bg-surface text-text-muted">
              <UserRound className="h-6 w-6" aria-hidden="true" />
            </div>
            <p className="text-caption text-text-muted">
              {secureSkinUrl && !skinFailed ? 'Loading skin preview…' : emptyStateMessage}
            </p>
          </div>
        )}
        {secureSkinUrl && (
          <img
            src={secureSkinUrl}
            alt=""
            aria-hidden="true"
            className="hidden"
            onLoad={() => setLoadedSkinUrl(secureSkinUrl)}
            onError={() => setFailedSkinUrl(secureSkinUrl)}
          />
        )}
      </div>

      <div className="mt-3 flex items-center justify-between gap-3">
        <div className="flex min-w-0 items-center gap-2 text-caption text-text-muted">
          <UserRound className="h-4 w-4 shrink-0 text-primary" />
          <span className="truncate">
            {skinLoaded ? 'Current account skin' : accountType === 'offline' ? 'Offline account' : 'Character preview'}
          </span>
        </div>
        {!playerName && (
          <button type="button" onClick={onAddAccount} className="btn-secondary shrink-0 px-3 py-1.5 text-caption">
            Add account
          </button>
        )}
      </div>
    </section>
  );
}
