"""Render MOMENTO's original offline loops. Requires NumPy and FFmpeg."""
from pathlib import Path
import subprocess
import numpy as np

RATE = 24000
SECONDS = 12
TIME = np.arange(RATE * SECONDS) / RATE
DESTINATION = Path(__file__).resolve().parents[1] / "assets/audio"


def note(signal, midi, start, duration, level, attack, release, decay=0):
    count = round(duration * RATE)
    t = np.arange(count) / RATE
    phase = 2 * np.pi * 440 * 2 ** ((midi - 69) / 12) * t
    envelope = np.minimum(1, t / attack) * np.minimum(1, (duration - t) / release)
    tone = np.sin(phase) + 0.19 * np.sin(2 * phase) + 0.06 * np.sin(3 * phase)
    indices = (round(start * RATE) + np.arange(count)) % signal.size
    np.add.at(signal, indices, level * tone * envelope * np.exp(-decay * t))


def make_loop(name, chords, pattern):
    signal = np.zeros(TIME.size)
    for step, chord in enumerate(chords):
        start = step * 3
        for offset, midi in enumerate(chord):
            note(signal, midi, start - 0.3 + offset * 0.04, 3.6, 0.055, 0.65, 0.8)
        note(signal, chord[0] - 12, start, 2.8, 0.055, 0.22, 0.8)
        for beat, voice in pattern:
            note(signal, chord[voice] + 12, start + beat, 0.9, 0.046, 0.035, 0.35, 3.0)
    encode(name, signal)


def encode(name, signal):
    DESTINATION.mkdir(parents=True, exist_ok=True)
    stereo = np.column_stack((signal, 0.94 * signal + 0.06 * np.roll(signal, 216)))
    subprocess.run(
        ["ffmpeg", "-v", "error", "-y", "-f", "s16le", "-ar", str(RATE), "-ac", "2",
         "-i", "-", "-codec:a", "libmp3lame", "-b:a", "40k", str(DESTINATION / f"{name}.mp3")],
        input=(32767 * np.clip(stereo, -1, 1)).astype("<i2").tobytes(),
        check=True,
    )


if __name__ == "__main__":
    make_loop("warm-tape", [(48, 55, 59, 64), (45, 52, 55, 60), (41, 48, 55, 57), (43, 50, 55, 59)],
              [(0.75, 2), (2.12, 1)])
    make_loop("morning-sun", [(50, 57, 61, 66), (47, 54, 57, 62), (43, 50, 54, 57), (45, 52, 57, 61)],
              [(0.15, 2), (0.9, 3), (1.65, 1), (2.4, 2)])
    make_loop("late-drive", [(45, 52, 55, 59), (41, 48, 52, 55), (48, 55, 59, 62), (43, 50, 53, 57)],
              [(0.35, 0), (1.3, 1), (2.25, 0)])
    rng = np.random.default_rng(413)
    bins = np.fft.rfftfreq(TIME.size, 1 / RATE)
    noise = np.fft.rfft(rng.normal(size=TIME.size))
    rain = np.fft.irfft(noise * (bins / (bins + 180)) / (1 + (bins / 2400) ** 2))
    rain *= 0.075 * (0.9 + 0.1 * np.cos(2 * np.pi * TIME / SECONDS))
    for midi in (45, 52, 57, 64):
        note(rain, midi, 0, SECONDS, 0.022, 2, 2)
    encode("soft-rain", rain)
