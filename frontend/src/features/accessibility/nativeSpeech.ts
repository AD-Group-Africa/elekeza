/**
 * Read-aloud inside the Android app.
 *
 * Android's in-app browser has no `speechSynthesis`. The app offers
 * `window.ElekezaSpeech` instead (android/.../SpeechBridge.java), and this file
 * gives it the browser's own names, so every "Listen" button works unchanged.
 */
interface NativeSpeech {
  speak(id: number, text: string, rate: number, pitch: number, language: string): void;
  cancel(): void;
}

type SpeechEventName = 'start' | 'end' | 'error';

declare global {
  interface Window {
    ElekezaSpeech?: NativeSpeech;
    __elekezaSpeech?: (id: number, event: SpeechEventName) => void;
  }
}

class NativeUtterance {
  rate = 1;
  pitch = 1;
  lang = '';
  voice: SpeechSynthesisVoice | null = null;
  onstart: (() => void) | null = null;
  onend: (() => void) | null = null;
  onerror: (() => void) | null = null;
  constructor(public text = '') {}
}

export function installNativeSpeech(): void {
  if (typeof window === 'undefined') return;
  const native = window.ElekezaSpeech;
  if (!native || Reflect.has(window, 'speechSynthesis')) return;
  let lastId = 0;
  let current: NativeUtterance | null = null;

  window.__elekezaSpeech = (id, event) => {
    if (id !== lastId || !current) return;
    const utterance = current;
    if (event !== 'start') current = null;
    utterance[`on${event}`]?.();
  };

  const cancel = () => {
    const stopped = current;
    current = null;
    native.cancel();
    stopped?.onend?.();
  };

  Object.defineProperty(window, 'SpeechSynthesisUtterance', { configurable: true, value: NativeUtterance });
  Object.defineProperty(window, 'speechSynthesis', {
    configurable: true,
    value: {
      getVoices: () => [],
      speak: (utterance: NativeUtterance) => {
        current = utterance;
        lastId += 1;
        native.speak(lastId, utterance.text, utterance.rate, utterance.pitch, utterance.voice?.lang ?? utterance.lang);
      },
      cancel,
      // the phone's voice cannot pause, so pausing stops it
      pause: cancel,
      resume: () => undefined,
    },
  });
}
