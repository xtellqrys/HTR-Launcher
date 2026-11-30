import { ErrorBoundary } from './components/ErrorBoundary';
import { AppShell } from './components/AppShell';

export default function App() {
  return (
    <ErrorBoundary>
      <AppShell />
    </ErrorBoundary>
  );
}