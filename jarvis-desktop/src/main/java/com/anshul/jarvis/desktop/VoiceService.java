
package com.anshul.jarvis.desktop;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.TargetDataLine;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;

import java.nio.file.Files;
import java.nio.file.Path;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

public final class VoiceService implements AutoCloseable {

    private static final float SAMPLE_RATE = 16000.0f;

    private static final String STOP_PYTHON_PATH =
            "D:\\Jarvis\\stop-test\\venv\\Scripts\\python.exe";

    private static final String STOP_SCRIPT =
            "D:\\Jarvis\\stop-test\\stop_detector.py";

    private static final int SILENCE_LIMIT_MS = 1200;
    private static final int MAX_COMMAND_MS = 12000;
    private static final int MIN_COMMAND_MS = 700;
    private static final int FOLLOW_UP_WINDOW_MS = 10_000;

    private volatile long followUpDeadlineNanos = 0;

    private final AtomicBoolean speechStoppedByUser =
            new AtomicBoolean(false);

    private final Consumer<String> onCommand;
    private final Consumer<String> onStatus;

    private final WhisperService whisperService =
            new WhisperService();

    private final DeepgramWakeWordListener deepgramWakeWordListener =
            new DeepgramWakeWordListener();

    private final AtomicBoolean running =
            new AtomicBoolean(false);

    private final AtomicBoolean stopCommandSent =
            new AtomicBoolean(false);

    private final ExecutorService executor =
            Executors.newSingleThreadExecutor(r -> {
                Thread thread = new Thread(r, "jarvis-voice-listener");
                thread.setDaemon(true);
                return thread;
            });

    private final ExecutorService stopDetectorExecutor =
            Executors.newSingleThreadExecutor(r -> {
                Thread thread = new Thread(r, "jarvis-stop-detector");
                thread.setDaemon(true);
                return thread;
            });

    private final Object processLock = new Object();

    private volatile Process stopDetectorProcess;

    private volatile TargetDataLine microphone;

    private volatile boolean speaking;
    private volatile boolean closed;

    public VoiceService(
            Path ignoredModelPath,
            Consumer<String> onCommand,
            Consumer<String> onStatus
    ) {
        this.onCommand = onCommand;
        this.onStatus = onStatus;
    }

    public boolean isRunning() {
        return running.get();
    }

    public void start() {

        if (closed || !running.compareAndSet(false, true)) {
            return;
        }

        executor.submit(() -> {

            while (running.get() && !closed) {

                try {

                    if (speaking) {
                        Thread.sleep(100);
                        continue;
                    }

                    // Check whether the follow-up window is active.
                    long deadline = followUpDeadlineNanos;

                    if (deadline > 0) {

                        if (System.nanoTime() < deadline) {
                            recordAndTranscribe(true);
                            continue;
                        }

                        followUpDeadlineNanos = 0;
                    }

                    // Normal wake-word mode.
                    boolean detected = waitForWakeWord();

                    if (!detected || !running.get() || speaking) {
                        continue;
                    }

                    recordAndTranscribe(false);

                } catch (InterruptedException e) {

                    Thread.currentThread().interrupt();
                    break;

                } catch (Exception e) {

                    if (running.get() && !closed && !speaking) {
                        onStatus.accept(
                                "Voice error: " + e.getMessage()
                        );
                    }

                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }

            running.set(false);
        });
    }

    /*
     * Called by SpeechService whenever JARVIS starts or stops speaking.
     */
    public void setSpeaking(boolean value) {

        if (closed || !running.get()) {
            return;
        }

        if (speaking == value) {
            return;
        }

        speaking = value;

        if (value) {

            followUpDeadlineNanos = 0;
            stopCommandSent.set(false);

            // Release microphone from Deepgram wake-word listening.
            terminateWakeWordProcess();

            onStatus.accept("Listening for STOP...");

            stopDetectorExecutor.submit(this::runStopDetector);

        } else {

            stopStopDetectorProcess();

            // If the user interrupted JARVIS, do not activate follow-up mode.
            if (speechStoppedByUser.compareAndSet(true, false)) {

                followUpDeadlineNanos = 0;

                onStatus.accept("Listening for Hey JARVIS");

            } else {

                // JARVIS finished speaking normally.
                followUpDeadlineNanos =
                        System.nanoTime()
                                + TimeUnit.MILLISECONDS.toNanos(
                                FOLLOW_UP_WINDOW_MS
                        );

                onStatus.accept("Follow-up mode • Speak now");
            }
        }
    }

    /*
     * Runs the dedicated STOP detector while JARVIS is speaking.
     */
    private void runStopDetector() {

        Process process = null;

        try {

            if (closed || !running.get() || !speaking) {
                return;
            }

            if (!Files.isRegularFile(Path.of(STOP_PYTHON_PATH))) {
                throw new IOException(
                        "STOP Python interpreter not found: "
                                + STOP_PYTHON_PATH
                );
            }

            if (!Files.isRegularFile(Path.of(STOP_SCRIPT))) {
                throw new IOException(
                        "STOP detector script not found: "
                                + STOP_SCRIPT
                );
            }

            // Ensure the previous Deepgram listener has released the microphone.
            terminateWakeWordProcess();

            Thread.sleep(300);

            if (closed || !running.get() || !speaking) {
                return;
            }

            ProcessBuilder builder = new ProcessBuilder(
                    STOP_PYTHON_PATH,
                    "-u",
                    STOP_SCRIPT
            );

            builder.redirectErrorStream(true);

            process = builder.start();

            synchronized (processLock) {

                if (closed || !running.get() || !speaking) {
                    process.destroyForcibly();
                    return;
                }

                stopDetectorProcess = process;
            }

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream()))) {

                String output;

                while (!closed
                        && running.get()
                        && speaking
                        && (output = reader.readLine()) != null) {

                    if (!output.isBlank()) {
                        System.out.println("[STOP Detector] " + output);
                    }

                    if (output.startsWith("DETECTED:")) {

                        if (stopCommandSent.compareAndSet(false, true)) {

                            System.out.println(
                                    "[JARVIS] STOP command detected!"
                            );

                            speechStoppedByUser.set(true);

                            submitCommand("__STOP_SPEAKING__");
                        }

                        break;
                    }
                }
            }

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();

        } catch (Exception e) {

            if (!closed && speaking) {

                onStatus.accept(
                        "STOP detector error: " + e.getMessage()
                );

                System.err.println(
                        "STOP detector error: " + e.getMessage()
                );
            }

        } finally {

            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }

            synchronized (processLock) {
                if (stopDetectorProcess == process) {
                    stopDetectorProcess = null;
                }
            }
        }
    }

    private void stopStopDetectorProcess() {

        Process process;

        synchronized (processLock) {
            process = stopDetectorProcess;
            stopDetectorProcess = null;
        }

        if (process != null && process.isAlive()) {
            process.destroyForcibly();
        }
    }

    /*
     * Stops the active Deepgram wake-word listener.
     */
    private void terminateWakeWordProcess() {
        deepgramWakeWordListener.stop();
    }

    /*
     * Listens for Hey JARVIS using Deepgram Nova-3.
     */
    private boolean waitForWakeWord() throws Exception {

        if (speaking || closed || !running.get()) {
            return false;
        }

        onStatus.accept("Listening for Hey JARVIS...");

        boolean detected =
                deepgramWakeWordListener.listenForWakeWord();

        if (detected && running.get() && !speaking && !closed) {

            onStatus.accept(
                    "Wake word detected — say your command"
            );

            return true;
        }

        if (running.get() && !speaking && !closed) {
            onStatus.accept("Listening for Hey JARVIS...");
        }

        return false;
    }

    private void recordAndTranscribe(boolean followUp) {

        Path audioFile = null;
        TargetDataLine line = null;

        try {

            onStatus.accept("Recording command...");

            AudioFormat format = new AudioFormat(
                    SAMPLE_RATE,
                    16,
                    1,
                    true,
                    false
            );

            line = (TargetDataLine) AudioSystem.getTargetDataLine(format);
            microphone = line;

            line.open(format);
            line.start();

            ByteArrayOutputStream audio = new ByteArrayOutputStream();

            byte[] buffer = new byte[2048];

            long waitingStartedAt = System.nanoTime();
            long commandStartedAt = 0;
            long lastSoundAt = 0;

            boolean commandStarted = !followUp;

            if (!followUp) {
                commandStartedAt = waitingStartedAt;
                lastSoundAt = waitingStartedAt;
            }

            while (running.get() && !closed && !speaking) {

                int count = line.read(buffer, 0, buffer.length);

                if (count <= 0) {
                    continue;
                }

                long now = System.nanoTime();

                // In follow-up mode, wait for actual speech.
                if (followUp && !commandStarted) {

                    if (now >= followUpDeadlineNanos) {
                        break;
                    }

                    if (hasVoiceEnergy(buffer, count)) {

                        commandStarted = true;
                        commandStartedAt = now;
                        lastSoundAt = now;

                        // The follow-up window is now consumed.
                        followUpDeadlineNanos = 0;

                        onStatus.accept(
                                "Recording follow-up command..."
                        );
                    }

                    if (!commandStarted) {
                        continue;
                    }
                }

                audio.write(buffer, 0, count);

                if (hasVoiceEnergy(buffer, count)) {
                    lastSoundAt = now;
                }

                long elapsedMs =
                        (now - commandStartedAt) / 1_000_000L;

                long silenceMs =
                        (now - lastSoundAt) / 1_000_000L;

                if (elapsedMs >= MIN_COMMAND_MS
                        && silenceMs >= SILENCE_LIMIT_MS) {
                    break;
                }

                if (elapsedMs >= MAX_COMMAND_MS) {
                    break;
                }
            }

            if (followUp && !commandStarted) {

                followUpDeadlineNanos = 0;

                onStatus.accept("Listening for Hey JARVIS");
                return;
            }

            if (!running.get() || closed || speaking) {
                return;
            }

            byte[] pcm = audio.toByteArray();

            if (pcm.length < 9600) {

                onStatus.accept(
                        "Command too short — listening again"
                );

                return;
            }

            audioFile = Files.createTempFile(
                    "jarvis-command-",
                    ".wav"
            );

            try (
                    ByteArrayInputStream bytes =
                            new ByteArrayInputStream(pcm);

                    AudioInputStream audioStream =
                            new AudioInputStream(
                                    bytes,
                                    format,
                                    pcm.length / 2L
                            )
            ) {

                AudioSystem.write(
                        audioStream,
                        javax.sound.sampled.AudioFileFormat.Type.WAVE,
                        audioFile.toFile()
                );
            }

            // Release microphone before Whisper starts.
            line.stop();
            line.close();

            microphone = null;
            line = null;

            onStatus.accept("Transcribing with Whisper...");

            String transcript = whisperService.transcribe(audioFile);
            transcript = normalize(transcript);

            if (!transcript.isBlank()
                    && running.get()
                    && !closed) {

                if (isStopCommand(transcript)) {
                    submitCommand("__STOP_SPEAKING__");
                } else {
                    submitCommand(transcript);
                }

            } else if (running.get() && !closed) {

                onStatus.accept(
                        "No speech recognized — try again"
                );
            }

        } catch (Exception e) {

            if (running.get() && !closed) {

                onStatus.accept(
                        "Whisper error: " + e.getMessage()
                );
            }

        } finally {

            if (line != null) {
                line.stop();
                line.close();
            }

            microphone = null;

            if (audioFile != null) {
                try {
                    Files.deleteIfExists(audioFile);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private boolean hasVoiceEnergy(byte[] buffer, int length) {

        long sum = 0;
        int samples = length / 2;

        if (samples == 0) {
            return false;
        }

        for (int i = 0; i + 1 < length; i += 2) {

            int low = buffer[i] & 0xff;
            int high = buffer[i + 1];

            short sample = (short) ((high << 8) | low);

            sum += Math.abs((int) sample);
        }

        long average = sum / samples;

        return average > 450;
    }

    private String normalize(String text) {

        return text.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private boolean isStopCommand(String text) {

        String normalized = normalize(text);

        return normalized.matches(
                ".*\\b(stop|stop talking|be quiet|silence|quiet)\\b.*"
        );
    }

    private void submitCommand(String command) {

        if (command == null || command.isBlank()) {
            return;
        }

        onStatus.accept("Command received");
        onCommand.accept(command);
    }

    @Override
    public void close() {

        closed = true;
        running.set(false);
        speaking = false;

        terminateWakeWordProcess();
        stopStopDetectorProcess();

        TargetDataLine line = microphone;

        if (line != null) {
            line.stop();
            line.close();
        }

        executor.shutdownNow();
        stopDetectorExecutor.shutdownNow();
    }
}
