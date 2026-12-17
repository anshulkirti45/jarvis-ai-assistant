
package com.anshul.jarvis.desktop;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;

public class WhisperService {

    private static final String API_URL =
            "https://api.groq.com/openai/v1/audio/transcriptions";

    private static final String MODEL = "whisper-large-v3";

    private static final long MAX_FILE_SIZE =
            25L * 1024 * 1024;

    private static final String PROMPT =
            "English voice commands for a desktop assistant. " +
                    "Common terms include JARVIS, Notepad, Calculator, " +
                    "Chrome, Google, IntelliJ IDEA, Playwright and Spring Boot.";

    private final HttpClient httpClient;

    public WhisperService() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(20))
                .build();
    }

    public String transcribe(Path audioFile) throws Exception {

        if (audioFile == null || !Files.isRegularFile(audioFile)) {
            throw new IOException("Audio file not found: " + audioFile);
        }

        long fileSize = Files.size(audioFile);

        if (fileSize == 0) {
            throw new IOException("Audio file is empty.");
        }

        if (fileSize > MAX_FILE_SIZE) {
            throw new IOException(
                    "Audio file exceeds Groq's 25 MB free-tier limit."
            );
        }

        String apiKey = System.getenv("GROQ_API_KEY");

        if (apiKey == null || apiKey.isBlank()) {
            throw new IOException(
                    "GROQ_API_KEY environment variable is not configured."
            );
        }

        String boundary = "----JarvisBoundary" + UUID.randomUUID();

        byte[] audioBytes = Files.readAllBytes(audioFile);

        String fileName = audioFile.getFileName().toString();

        String contentType = Files.probeContentType(audioFile);

        if (contentType == null) {
            contentType = "application/octet-stream";
        }

        ByteArrayOutputStream body = new ByteArrayOutputStream();

        writeTextPart(body, boundary, "model", MODEL);
        writeTextPart(body, boundary, "language", "en");
        writeTextPart(body, boundary, "temperature", "0.0");
        writeTextPart(body, boundary, "response_format", "text");
        writeTextPart(body, boundary, "prompt", PROMPT);

        writeText(body,
                "--" + boundary + "\r\n" +
                        "Content-Disposition: form-data; name=\"file\"; filename=\"" +
                        fileName + "\"\r\n" +
                        "Content-Type: " + contentType + "\r\n\r\n"
        );

        body.write(audioBytes);

        writeText(body, "\r\n--" + boundary + "--\r\n");

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(API_URL))
                .timeout(Duration.ofSeconds(120))
                .header("Authorization", "Bearer " + apiKey)
                .header(
                        "Content-Type",
                        "multipart/form-data; boundary=" + boundary
                )
                .POST(HttpRequest.BodyPublishers.ofByteArray(
                        body.toByteArray()
                ))
                .build();

        HttpResponse<String> response = httpClient.send(
                request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
        );

        if (response.statusCode() < 200 ||
                response.statusCode() >= 300) {

            throw new IOException(
                    "Groq transcription failed. HTTP " +
                            response.statusCode() + ": " +
                            response.body()
            );
        }

        String transcript = response.body().trim();

        if (transcript.isBlank()) {
            throw new IOException(
                    "Groq returned an empty transcript."
            );
        }

        return transcript;
    }

    private void writeTextPart(
            ByteArrayOutputStream body,
            String boundary,
            String name,
            String value
    ) throws IOException {

        writeText(body,
                "--" + boundary + "\r\n" +
                        "Content-Disposition: form-data; name=\"" +
                        name + "\"\r\n\r\n" +
                        value + "\r\n"
        );
    }

    private void writeText(
            ByteArrayOutputStream body,
            String value
    ) throws IOException {

        body.write(value.getBytes(StandardCharsets.UTF_8));
    }
}
