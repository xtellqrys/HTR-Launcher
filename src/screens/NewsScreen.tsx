import { Newspaper } from 'lucide-react';
import { LauncherNews } from '../components/LauncherNews';
import { useAppStore } from '../stores/appStore';

export function NewsScreen() {
  const { settings } = useAppStore();

  return (
    <div className="mx-auto max-w-6xl space-y-6 animate-in">
      <header className="flex items-start gap-4 border-b border-border pb-5">
        <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
          <Newspaper className="h-6 w-6" aria-hidden="true" />
        </div>
        <div>
          <h1 className="text-heading font-semibold">News</h1>
          <p className="mt-1 text-caption text-text-muted">
            Updates and announcements from your configured feed.
          </p>
        </div>
      </header>
      <LauncherNews feedUrl={settings.newsFeedUrl} maxItems={12} />
    </div>
  );
}
