import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './App.tsx'
import { followAuthChangesInOtherTabs } from '@/api/auth'
import { ServerUnavailableScreen } from '@/components/ui/server-unavailable'
import { startApp } from '@/lib/startApp'

const root = createRoot(document.getElementById('root')!)

followAuthChangesInOtherTabs()

void startApp({
  showApp: () => root.render(
    <StrictMode>
      <App />
    </StrictMode>,
  ),
  showUnavailable: (retry) => root.render(
    <StrictMode>
      <ServerUnavailableScreen onRetry={retry} />
    </StrictMode>,
  ),
})
