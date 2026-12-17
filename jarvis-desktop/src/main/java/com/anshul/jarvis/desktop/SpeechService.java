
package com.anshul.jarvis.desktop;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

public class SpeechService implements AutoCloseable {

    private static final String API_URL =
            "https://api.deepgram.com/v1/speak?model=aura-2-orion-en&encoding=linear16&container=wav&sample_rate=24000";

    private final ExecutorService executor =
            Executors.newSingleThreadExecutor();

    private final HttpClient httpClient =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(20))
                    .build();

    private final AtomicLong speechVersion = new AtomicLong(0);

    private volatile SourceDataLine activeLine;
    private volatile CompletableFuture<?> activeRequest;

    private volatile boolean speaking = false;
    private volatile boolean closed = false;

    private volatile Runnable onSpeakingChanged = () -> {};

    public void setOnSpeakingChanged(Runnable callback) {
        this.onSpeakingChanged =
                callback == null ? () -> {} : callback;
    }

    public void speak(String text) {

        System.out.println("TTS: speak() called");

        if (text == null || text.isBlank() || closed) {
            return;
        }

        long version = speechVersion.incrementAndGet();

        stopCurrentAudio();

        executor.submit(() -> {

            SourceDataLine line = null;

            try {

                if (closed || version != speechVersion.get()) {
                    return;
                }

                String apiKey = System.getenv("DEEPGRAM_API_KEY");

                if (apiKey == null || apiKey.isBlank()) {
                    throw new IllegalStateException(
                            "DEEPGRAM_API_KEY environment variable is missing."
                    );
                }

                String json = "{\"text\":\"" +
                        escapeJson(text) + "\"}";

                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(API_URL))
                        .timeout(Duration.ofSeconds(60))
                        .header("Authorization", "Token " + apiKey)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(
                                json, StandardCharsets.UTF_8))
                        .build();

                CompletableFuture<HttpResponse<byte[]>> future =
                        httpClient.sendAsync(
                                request,
                                HttpResponse.BodyHandlers.ofByteArray()
                        );

                activeRequest = future;

                System.out.println("TTS: Sending request to Deepgram...");

                HttpResponse<byte[]> response = future.get();

                System.out.println("TTS: Deepgram response status: "
                        + response.statusCode());

                System.out.println("TTS: Audio bytes received: "
                        + response.body().length);

                if (version != speechVersion.get() || closed) {
                    return;
                }

                if (response.statusCode() != 200) {
                    throw new RuntimeException(
                            "Deepgram TTS error: HTTP " +
                                    response.statusCode() + " - " +
                                    new String(response.body(),
                                            StandardCharsets.UTF_8)
                    );
                }

                byte[] audio = response.body();

                try (AudioInputStream audioStream =
                             AudioSystem.getAudioInputStream(
                                     new ByteArrayInputStream(audio))) {

                    var format = audioStream.getFormat();

                    DataLine.Info info = new DataLine.Info(
                            SourceDataLine.class,
                            format
                    );

                    line = (SourceDataLine) AudioSystem.getLine(info);

                    line.open(format);
                    activeLine = line;

                    if (version != speechVersion.get() || closed) {
                        line.close();
                        return;
                    }

                    speaking = true;
                    onSpeakingChanged.run();

                    line.start();

                    byte[] buffer = new byte[4096];
                    int bytesRead;

                    while ((bytesRead = audioStream.read(buffer)) != -1
                            && version == speechVersion.get()
                            && !closed) {

                        line.write(buffer, 0, bytesRead);
                    }

                    if (version == speechVersion.get() && !closed) {
                        line.drain();
                    }

                    line.stop();
                    line.close();
                }

            } catch (InterruptedException e) {

                Thread.currentThread().interrupt();

            } catch (Exception e) {

                if (version == speechVersion.get() && !closed) {
                    System.err.println(
                            "Speech error: " + e.getMessage()
                    );
                    e.printStackTrace();
                }

            } finally {

                if (line != null && line.isOpen()) {
                    line.stop();
                    line.close();
                }

                if (activeLine == line) {
                    activeLine = null;
                }

                if (activeRequest != null) {
                    activeRequest = null;
                }

                if (version == speechVersion.get()) {
                    speaking = false;
                    onSpeakingChanged.run();
                }
            }
        });
    }

    private String escapeJson(String text) {
        return text.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private void stopCurrentAudio() {

        CompletableFuture<?> request = activeRequest;

        if (request != null) {
            request.cancel(true);
        }

        SourceDataLine line = activeLine;

        if (line != null) {
            line.stop();
            line.close();
        }
    }

    public boolean isSpeaking() {
        return speaking;
    }

    public void stop() {

        speechVersion.incrementAndGet();

        speaking = false;

        stopCurrentAudio();

        onSpeakingChanged.run();
    }

    @Override
    public void close() {

        closed = true;

        stop();

        executor.shutdownNow();
    }
}
