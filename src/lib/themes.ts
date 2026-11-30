export type ThemeId = 'midnight' | 'aurora' | 'sunset' | 'mono' | 'light';

export interface HtrThemeConfig {
  theme: ThemeId;
  primaryColor: string;
  accentColor: string;
  backgroundColor: string;
  gradientStart: string;
  gradientEnd: string;
  cornerRadius: number;
  fontFamily: 'minecraft:default';
  blurEnabled: boolean;
}

export interface ThemeBackground {
  type: 'theme' | 'image' | 'black' | 'custom';
  value: string;
  startColor?: string;
  endColor?: string;
}

export const themeOptions: Array<{
  id: ThemeId;
  label: string;
  preview: string;
  primaryColor: string;
  accentColor: string;
  backgroundColor: string;
  gradientStart: string;
  gradientEnd: string;
}> = [
  {
    id: 'midnight',
    label: 'Midnight',
    primaryColor: '#B69CFF',
    accentColor: '#B69CFF',
    backgroundColor: '#111318',
    gradientStart: '#111318',
    gradientEnd: '#222630',
    preview: 'linear-gradient(135deg, #111318, #222630)',
  },
  {
    id: 'aurora',
    label: 'Aurora',
    primaryColor: '#76D8BA',
    accentColor: '#92E7CE',
    backgroundColor: '#10191A',
    gradientStart: '#10191A',
    gradientEnd: '#202F30',
    preview: 'linear-gradient(135deg, #10191a, #202f30)',
  },
  {
    id: 'sunset',
    label: 'Sunset',
    primaryColor: '#F0A678',
    accentColor: '#F6C37C',
    backgroundColor: '#1B1418',
    gradientStart: '#1B1418',
    gradientEnd: '#30232A',
    preview: 'linear-gradient(135deg, #1b1418, #30232a)',
  },
  {
    id: 'mono',
    label: 'Mono',
    primaryColor: '#D0D4DD',
    accentColor: '#BFC5D0',
    backgroundColor: '#111214',
    gradientStart: '#111214',
    gradientEnd: '#26292E',
    preview: 'linear-gradient(135deg, #111214, #26292e)',
  },
  {
    id: 'light',
    label: 'Light',
    primaryColor: '#6248C5',
    accentColor: '#674BD1',
    backgroundColor: '#F5F6FA',
    gradientStart: '#F5F6FA',
    gradientEnd: '#EDF0F6',
    preview: 'linear-gradient(135deg, #f5f6fa, #edf0f6)',
  },
];

const isHexColor = (value: string | undefined): value is string =>
  typeof value === 'string' && /^#[0-9a-fA-F]{6}$/.test(value);

export function createHtrThemeConfig(themeId: ThemeId, background: ThemeBackground): HtrThemeConfig {
  const selectedTheme = themeOptions.find((theme) => theme.id === themeId) ?? themeOptions[0];
  let gradientStart = selectedTheme.gradientStart;
  let gradientEnd = selectedTheme.gradientEnd;

  if (background.type === 'black') {
    gradientStart = '#000000';
    gradientEnd = '#202020';
  } else if (background.type === 'custom') {
    gradientStart = isHexColor(background.startColor) ? background.startColor : gradientStart;
    gradientEnd = isHexColor(background.endColor) ? background.endColor : gradientEnd;
  }

  return {
    theme: selectedTheme.id,
    primaryColor: selectedTheme.primaryColor,
    accentColor: selectedTheme.accentColor,
    backgroundColor: selectedTheme.backgroundColor,
    gradientStart,
    gradientEnd,
    cornerRadius: 12,
    fontFamily: 'minecraft:default',
    blurEnabled: true,
  };
}

export function normalizeTheme(value: unknown): ThemeId | null {
  if (typeof value !== 'string') return null;
  const currentTheme = themeOptions.find((theme) => theme.id === value);
  if (currentTheme) return currentTheme.id;
  if (value === 'default') return 'midnight';
  if (value === 'neon') return 'aurora';
  if (value === 'cosmic') return 'sunset';
  return null;
}
