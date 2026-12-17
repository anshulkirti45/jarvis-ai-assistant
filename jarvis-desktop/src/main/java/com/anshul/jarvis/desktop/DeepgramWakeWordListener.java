
package com.anshul.jarvis.desktop;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.TargetDataLine;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DeepgramWakeWordListener {

    private static final float SAMPLE_RATE = 16000.0f;
    private static final int CHUNK_SIZE = 3200;

    private static final Pattern TRANSCRIPT_PATTERN =
            Pattern.compile("\"transcript\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");

    private final AtomicBoolean running = new AtomicBoolean(false);

    private volatile TargetDataLine microphone;
    private volatile WebSocket webSocket;

    public boolean listenForWakeWord() throws Exception {

        String apiKey = System.getenv("DEEPGRAM_API_KEY");

        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "DEEPGRAM_API_KEY environment variable is missing."
            );
        }

        if (!running.compareAndSet(false, true)) {
            return false;
        }

        CompletableFuture<Boolean> wakeDetected = new CompletableFuture<>();

        AudioFormat format = new AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                SAMPLE_RATE,
                16,
                1,
                2,
                SAMPLE_RATE,
                false
        );

        try {
            DataLine.Info info =
                    new DataLine.Info(TargetDataLine.class, format);

            TargetDataLine line =
                    (TargetDataLine) AudioSystem.getLine(info);

            microphone = line;
            line.open(format);
            line.start();

            String url = "wss://api.deepgram.com/v1/listen"
                    + "?model=nova-3"
                    + "&language=en-US"
                    + "&encoding=linear16"
                    + "&sample_rate=16000"
                    + "&channels=1"
                    + "&interim_results=true"
                    + "&vad_events=true"
                    + "&endpointing=300"
                    + "&keyterm=" + URLEncoder.encode(
                    "Hey JARVIS",
                    StandardCharsets.UTF_8
            );

            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(15))
                    .build();

            WebSocket socket = client.newWebSocketBuilder()
                    .connectTimeout(Duration.ofSeconds(15))
                    .header("Authorization", "Token " + apiKey)
                    .buildAsync(
                            URI.create(url),
                            new WebSocket.Listener() {

                                private final StringBuilder message =
                                        new StringBuilder();

                                @Override
                                public void onOpen(WebSocket socket) {
                                    socket.request(1);
                                }

                                @Override
                                public CompletionStage<?> onText(
                                        WebSocket socket,
                                        CharSequence data,
                                        boolean last
                                ) {
                                    message.append(data);

                                    if (last) {
                                        String json = message.toString();
                                        message.setLength(0);

                                        String transcript =
                                                extractTranscript(json);

                                        String normalized =
                                                normalize(transcript);

                                        if (normalized.startsWith("hey jarvis")) {
                                            wakeDetected.complete(true);
                                            running.set(false);
                                        }
                                    }

                                    socket.request(1);

                                    return CompletableFuture.completedFuture(null);
                                }

                                @Override
                                public CompletionStage<?> onClose(
                                        WebSocket socket,
                                        int statusCode,
                                        String reason
                                ) {
                                    if (!wakeDetected.isDone()) {
                                        wakeDetected.complete(false);
                                    }

                                    return CompletableFuture.completedFuture(null);
                                }

                                @Override
                                public void onError(
                                        WebSocket socket,
                                        Throwable error
                                ) {
                                    wakeDetected.completeExceptionally(error);
                                }
                            }
                    ).join();

            webSocket = socket;

            byte[] buffer = new byte[CHUNK_SIZE];

            while (running.get() && !wakeDetected.isDone()) {

                int bytesRead = line.read(
                        buffer,
                        0,
                        buffer.length
                );

                if (bytesRead <= 0 || !running.get()) {
                    continue;
                }

                byte[] audioChunk = new byte[bytesRead];

                System.arraycopy(
                        buffer,
                        0,
                        audioChunk,
                        0,
                        bytesRead
                );

                socket.sendBinary(
                        ByteBuffer.wrap(audioChunk),
                        true
                ).join();
            }

            return wakeDetected.get();

        } finally {
            stop();
        }
    }

    public void stop() {

        running.set(false);

        TargetDataLine line = microphone;
        microphone = null;

        if (line != null) {
            try {
                line.stop();
                line.close();
            } catch (Exception ignored) {
            }
        }

        WebSocket socket = webSocket;
        webSocket = null;

        if (socket != null) {
            try {
                socket.sendClose(
                        WebSocket.NORMAL_CLOSURE,
                        "Wake-word listener stopped"
                );
            } catch (Exception ignored) {
            }
        }
    }

    private static String extractTranscript(String json) {

        Matcher matcher = TRANSCRIPT_PATTERN.matcher(json);

        if (!matcher.find()) {
            return "";
        }

        return matcher.group(1)
                .replace("\\\"", "\"")
                .replace("\\\\", "\\")
                .replace("\\n", " ")
                .replace("\\r", " ");
    }

    private static String normalize(String text) {

        if (text == null) {
            return "";
        }

        return text.toLowerCase()
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
