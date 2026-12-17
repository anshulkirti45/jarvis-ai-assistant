import time
import numpy as np
import pyaudiowpatch as pyaudio
import sherpa_onnx


from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent

MODEL_DIR = (
    BASE_DIR
    / "models"
    / "sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01"
)

KEYWORD_FILE = BASE_DIR / "stop_keywords.txt"

SAMPLE_RATE = 16000
CHUNK_SIZE = 1600
NUM_THREADS = 2


def main():
    print("Loading STOP detector...", flush=True)

    kws = sherpa_onnx.KeywordSpotter(
        tokens=str(MODEL_DIR / "tokens.txt"),
        encoder=str(MODEL_DIR / "encoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx"),
        decoder=str(MODEL_DIR / "decoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx"),
        joiner=str(MODEL_DIR / "joiner-epoch-12-avg-2-chunk-16-left-64.int8.onnx"),
        keywords_file=str(KEYWORD_FILE),
        num_threads=NUM_THREADS,
        sample_rate=SAMPLE_RATE,
        keywords_score=1.5,
        keywords_threshold=0.25,
        provider="cpu"
    )

    stream = kws.create_stream()

    audio = pyaudio.PyAudio()
    microphone = None

    try:
        mic = audio.get_default_input_device_info()

        microphone = audio.open(
            format=pyaudio.paInt16,
            channels=1,
            rate=SAMPLE_RATE,
            input=True,
            input_device_index=mic["index"],
            frames_per_buffer=CHUNK_SIZE
        )

        print("STOP DETECTOR READY", flush=True)

        while True:
            data = microphone.read(
                CHUNK_SIZE,
                exception_on_overflow=False
            )

            samples = np.frombuffer(
                data,
                dtype=np.int16
            ).astype(np.float32) / 32768.0

            stream.accept_waveform(SAMPLE_RATE, samples)

            while kws.is_ready(stream):
                kws.decode_stream(stream)

            result = kws.get_result(stream)

            if result:
                print(
                    f"DETECTED: {result} | "
                    f"Time: {time.strftime('%H:%M:%S')}",
                    flush=True
                )

                kws.reset_stream(stream)

    except KeyboardInterrupt:
        print("Stopping detector...", flush=True)

    finally:
        if microphone is not None:
            microphone.stop_stream()
            microphone.close()

        audio.terminate()


if __name__ == "__main__":
    main()