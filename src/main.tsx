import {createRoot} from 'react-dom/client';
import {registerSW} from 'virtual:pwa-register';
import App from './App.tsx';
import './index.css';
import {installApiBaseFetchInterceptor} from './utils/apiBase';

installApiBaseFetchInterceptor();

if (typeof window !== 'undefined') {
  window.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault();
    (window as unknown as { __AVOPLAY_DEFERRED_PROMPT__?: Event }).__AVOPLAY_DEFERRED_PROMPT__ = e;
  });
}

if (typeof window !== 'undefined' && window.self === window.top) {
  registerSW({ immediate: true });
}

createRoot(document.getElementById('root')!).render(<App />);
