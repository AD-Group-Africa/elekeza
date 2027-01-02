import { afterEach, describe, expect, it, vi } from 'vitest';
import { installNativeSpeech } from './nativeSpeech';

const forget = (name: string) => delete (window as unknown as Record<string, unknown>)[name];

afterEach(() => ['ElekezaSpeech', '__elekezaSpeech', 'speechSynthesis', 'SpeechSynthesisUtterance'].forEach(forget));

describe('read-aloud in the Android app', () => {
  it('leaves an ordinary browser alone', () => {
    installNativeSpeech();
    expect('speechSynthesis' in window).toBe(false);
  });

  it("speaks with the phone's voice and reports start and end", () => {
    const native = { speak: vi.fn(), cancel: vi.fn() };
    window.ElekezaSpeech = native;
    installNativeSpeech();

    const utterance = new SpeechSynthesisUtterance('Water moves around the Earth.');
    utterance.rate = 0.9;
    const seen: string[] = [];
    utterance.onstart = () => seen.push('start');
    utterance.onend = () => seen.push('end');
    window.speechSynthesis.speak(utterance);

    expect(native.speak).toHaveBeenCalledWith(1, 'Water moves around the Earth.', 0.9, 1, '');
    window.__elekezaSpeech?.(1, 'start');
    window.__elekezaSpeech?.(1, 'end');
    expect(seen).toEqual(['start', 'end']);
  });

  it('ignores a late signal from text that was replaced', () => {
    window.ElekezaSpeech = { speak: vi.fn(), cancel: vi.fn() };
    installNativeSpeech();
    const second = new SpeechSynthesisUtterance('two');
    const ended = vi.fn();
    second.onend = ended;
    window.speechSynthesis.speak(new SpeechSynthesisUtterance('one'));
    window.speechSynthesis.speak(second);
    window.__elekezaSpeech?.(1, 'end');
    expect(ended).not.toHaveBeenCalled();
    window.speechSynthesis.cancel();
    expect(ended).toHaveBeenCalledOnce();
  });
});
