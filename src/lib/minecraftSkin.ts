export function getMinecraftTextureUrl(value?: string): string | undefined {
  if (!value) return undefined;

  try {
    const url = new URL(value);
    if (
      url.hostname !== 'textures.minecraft.net'
      || url.username
      || url.password
      || url.port
      || !url.pathname.startsWith('/texture/')
    ) {
      return undefined;
    }

    if (url.protocol === 'http:') url.protocol = 'https:';
    return url.protocol === 'https:' ? url.href : undefined;
  } catch {
    return undefined;
  }
}
