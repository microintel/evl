import { settings } from './store.js';
import { audioUrl, warmAudio } from './dictionary.js';

export const supported = 'speechSynthesis' in window;
let player = null;

function tts(text) {
  if (!supported) return;
  try {
    speechSynthesis.cancel();
    const u = new SpeechSynthesisUtterance(text);
    u.lang = 'en-US';
    u.rate = 0.9;
    speechSynthesis.speak(u);
  } catch { /* ignore */ }
}

// Plays the recorded human pronunciation from the dictionary when we have it, otherwise the device voice.
export function speak(text, force = false) {
  if (!force && !settings().speech) return;
  stop();
  const url = audioUrl(text);
  if (!url) { warmAudio(text); tts(text); return; }
  try {
    player = new Audio(url);
    player.play().catch(() => tts(text));
  } catch { tts(text); }
}

export function stop() {
  if (player) { try { player.pause(); } catch { /* ignore */ } player = null; }
  if (supported) try { speechSynthesis.cancel(); } catch { /* ignore */ }
}
