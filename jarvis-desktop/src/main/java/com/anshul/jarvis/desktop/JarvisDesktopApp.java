
package com.anshul.jarvis.desktop;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.RotateTransition;
import javafx.animation.ScaleTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.StrokeLineCap;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

public class JarvisDesktopApp extends Application {

    private static final String API_URL =
            "http://localhost:8080/api/jarvis/process";

    private static final String DESKTOP_API_URL =
            "http://localhost:8080/api/jarvis/desktop";

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(java.time.Duration.ofSeconds(10))
            .build();

    private final ObjectMapper objectMapper = new ObjectMapper();

    // Existing chat UI
    private VBox messages;
    private TextField input;
    private Button sendButton;
    private Label status;
    private Label stateText;
    private ScrollPane chatScroll;

    // Animated visualizer
    private StackPane visualizer;
    private Circle core;
    private Circle innerRing;
    private Circle outerRing;
    private Circle orbitDot;

    // Animation controls
    private RotateTransition outerRotation;
    private RotateTransition innerRotation;
    private ScaleTransition pulseAnimation;
    private FadeTransition orbitFade;
    private ParallelTransition idleAnimation;

    // Voice and speech services
    private VoiceService voiceService;
    private final SpeechService speechService = new SpeechService();

    private boolean thinking = false;
    private boolean voiceAvailable = false;

    @Override
    public void start(Stage stage) {

        Label title = new Label("J.A.R.V.I.S.");
        title.setStyle(
                "-fx-font-size: 25px;" +
                        "-fx-font-weight: bold;" +
                        "-fx-text-fill: #69eaff;"
        );

        Label subtitle = new Label("PERSONAL AI ASSISTANT");
        subtitle.setStyle(
                "-fx-font-size: 10px;" +
                        "-fx-text-fill: #8099b5;" +
                        "-fx-letter-spacing: 3px;"
        );

        VBox branding = new VBox(5, title, subtitle);

        status = new Label("Initializing...");
        status.setStyle(
                "-fx-text-fill: #71e8c0;" +
                        "-fx-font-size: 12px;"
        );

        HBox header = new HBox(15, branding, status);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(18, 24, 18, 24));
        HBox.setHgrow(branding, Priority.ALWAYS);
        header.setStyle(
                "-fx-background-color: #0b1424;" +
                        "-fx-border-color: #203650;" +
                        "-fx-border-width: 0 0 1 0;"
        );

        // Visualizer
        createVisualizer();

        stateText = new Label("INITIALIZING SYSTEM");
        stateText.setStyle(
                "-fx-text-fill: #8ba9c6;" +
                        "-fx-font-size: 11px;" +
                        "-fx-letter-spacing: 2px;"
        );

        VBox visualizerSection = new VBox(
                14, visualizer, stateText
        );
        visualizerSection.setAlignment(Pos.CENTER);
        visualizerSection.setPadding(new Insets(20, 10, 16, 10));

        // Chat messages
        messages = new VBox(12);
        messages.setPadding(new Insets(18));
        messages.setFillWidth(true);

        chatScroll = new ScrollPane(messages);
        chatScroll.setFitToWidth(true);
        chatScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        chatScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        chatScroll.setStyle(
                "-fx-background: #080f1c;" +
                        "-fx-background-color: #080f1c;" +
                        "-fx-border-color: transparent;"
        );
        VBox.setVgrow(chatScroll, Priority.ALWAYS);

        addMessage(
                "JARVIS",
                "Systems online. Say “Hey JARVIS” to give me a voice command, " +
                        "or type a message below."
        );

        // Message input
        input = new TextField();
        input.setPromptText("Ask JARVIS anything...");
        input.setStyle(
                "-fx-background-color: #111e30;" +
                        "-fx-text-fill: #e4f3ff;" +
                        "-fx-prompt-text-fill: #6d829d;" +
                        "-fx-background-radius: 12;" +
                        "-fx-border-color: #263d59;" +
                        "-fx-border-radius: 12;" +
                        "-fx-padding: 13px;" +
                        "-fx-font-size: 13px;"
        );
        HBox.setHgrow(input, Priority.ALWAYS);

        sendButton = new Button("SEND");
        sendButton.setDefaultButton(true);
        sendButton.setStyle(
                "-fx-background-color: #087eaa;" +
                        "-fx-text-fill: white;" +
                        "-fx-font-weight: bold;" +
                        "-fx-background-radius: 10;" +
                        "-fx-padding: 12px 20px;" +
                        "-fx-cursor: hand;"
        );

        sendButton.setOnAction(event -> sendMessage());
        input.setOnAction(event -> sendMessage());

        HBox inputRow = new HBox(10, input, sendButton);
        inputRow.setAlignment(Pos.CENTER);
        inputRow.setPadding(new Insets(14, 18, 18, 18));
        inputRow.setStyle("-fx-background-color: #0b1424;");

        VBox chatSection = new VBox(0, chatScroll, inputRow);
        VBox.setVgrow(chatSection, Priority.ALWAYS);

        BorderPane root = new BorderPane();
        root.setTop(header);

        VBox center = new VBox(0, visualizerSection, chatSection);
        VBox.setVgrow(chatSection, Priority.ALWAYS);
        root.setCenter(center);
        root.setStyle("-fx-background-color: #080f1c;");

        Scene scene = new Scene(root, 900, 760);

        stage.setTitle("JARVIS - Personal AI Assistant");
        stage.setMinWidth(600);
        stage.setMinHeight(600);
        stage.setScene(scene);
        stage.show();

        startIdleAnimation();
        initializeVoice();

        input.requestFocus();
    }

    private void createVisualizer() {

        visualizer = new StackPane();
        visualizer.setMinSize(210, 210);
        visualizer.setPrefSize(210, 210);
        visualizer.setMaxSize(210, 210);

        outerRing = new Circle(82);
        outerRing.setFill(Color.TRANSPARENT);
        outerRing.setStroke(Color.web("#176b91"));
        outerRing.setStrokeWidth(1.5);
        outerRing.getStrokeDashArray().addAll(8.0, 7.0);

        innerRing = new Circle(62);
        innerRing.setFill(Color.TRANSPARENT);
        innerRing.setStroke(Color.web("#18b8d7"));
        innerRing.setStrokeWidth(2);
        innerRing.getStrokeDashArray().addAll(35.0, 12.0);
        innerRing.setStrokeLineCap(StrokeLineCap.ROUND);

        core = new Circle(37);
        core.setFill(Color.web("#092d48"));
        core.setStroke(Color.web("#55eaff"));
        core.setStrokeWidth(2);
        core.setEffect(new DropShadow(
                28, Color.web("#00bfff", 0.75)
        ));

        Circle innerCore = new Circle(26);
        innerCore.setFill(Color.web("#0c5273", 0.9));
        innerCore.setStroke(Color.web("#83f4ff", 0.8));
        innerCore.setStrokeWidth(1);

        Circle centerDot = new Circle(7);
        centerDot.setFill(Color.web("#d7fbff"));
        centerDot.setEffect(new DropShadow(
                12, Color.web("#00d9ff")
        ));

        orbitDot = new Circle(5);
        orbitDot.setFill(Color.web("#b6fbff"));
        orbitDot.setEffect(new DropShadow(
                12, Color.web("#00d9ff")
        ));

        StackPane coreGroup = new StackPane(
                core, innerCore, centerDot
        );

        visualizer.getChildren().addAll(
                outerRing,
                innerRing,
                coreGroup,
                orbitDot
        );

        // Put the orbiting dot near the outer edge.
        orbitDot.setTranslateX(82);
        orbitDot.setTranslateY(-4);

        outerRotation = new RotateTransition(
                Duration.seconds(18), outerRing
        );
        outerRotation.setByAngle(360);
        outerRotation.setCycleCount(Animation.INDEFINITE);

        innerRotation = new RotateTransition(
                Duration.seconds(9), innerRing
        );
        innerRotation.setByAngle(-360);
        innerRotation.setCycleCount(Animation.INDEFINITE);

        pulseAnimation = new ScaleTransition(
                Duration.seconds(1.6), core
        );
        pulseAnimation.setFromX(0.94);
        pulseAnimation.setFromY(0.94);
        pulseAnimation.setToX(1.08);
        pulseAnimation.setToY(1.08);
        pulseAnimation.setAutoReverse(true);
        pulseAnimation.setCycleCount(Animation.INDEFINITE);

        orbitFade = new FadeTransition(
                Duration.seconds(1.2), orbitDot
        );
        orbitFade.setFromValue(0.4);
        orbitFade.setToValue(1.0);
        orbitFade.setAutoReverse(true);
        orbitFade.setCycleCount(Animation.INDEFINITE);
    }

    private void startIdleAnimation() {
        if (outerRotation != null) {
            outerRotation.setRate(1.0);
            if (outerRotation.getStatus() != Animation.Status.RUNNING) {
                outerRotation.play();
            }
        }

        if (innerRotation != null) {
            innerRotation.setRate(1.0);
            if (innerRotation.getStatus() != Animation.Status.RUNNING) {
                innerRotation.play();
            }
        }

        if (pulseAnimation != null) {
            pulseAnimation.setRate(1.0);
            if (pulseAnimation.getStatus() != Animation.Status.RUNNING) {
                pulseAnimation.play();
            }
        }

        if (orbitFade != null &&
                orbitFade.getStatus() != Animation.Status.RUNNING) {
            orbitFade.play();
        }

        if (stateText != null) {
            stateText.setText(
                    voiceAvailable
                            ? "ONLINE • SAY HEY JARVIS"
                            : "ONLINE • TYPE TO CHAT"
            );
        }

        if (status != null) {
            status.setText(
                    voiceAvailable
                            ? "Ready • Voice enabled"
                            : "Ready • Text mode"
            );
        }
    }

    private void startThinkingAnimation() {
        if (outerRotation != null) {
            outerRotation.setRate(2.5);
        }

        if (innerRotation != null) {
            innerRotation.setRate(3.0);
        }

        if (pulseAnimation != null) {
            pulseAnimation.setRate(2.5);
        }

        if (stateText != null) {
            stateText.setText("PROCESSING REQUEST");
        }

        if (status != null) {
            status.setText("Thinking...");
        }
    }

    private void sendMessage() {

        if (thinking) {
            return;
        }

        String prompt = input.getText().trim();

        if (prompt.isEmpty()) {
            return;
        }

        thinking = true;
        input.clear();
        sendButton.setDisable(true);

        addMessage("YOU", prompt);
        addMessage("JARVIS", "Thinking...");

        startThinkingAnimation();

        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("message", prompt);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(API_URL))
                .header("Content-Type", "application/json")
                .timeout(java.time.Duration.ofSeconds(180))
                .POST(HttpRequest.BodyPublishers.ofString(
                        requestJson.toString()
                ))
                .build();

        CompletableFuture<HttpResponse<String>> future =
                httpClient.sendAsync(
                        request,
                        HttpResponse.BodyHandlers.ofString()
                );

        future.whenComplete((response, error) -> {
            if (error != null) {
                Platform.runLater(() ->
                        showRequestError(
                                "I couldn't connect to the backend. " +
                                        "Make sure Spring Boot is running on port 8080."
                        )
                );
                return;
            }

            Platform.runLater(() -> {
                if (response.statusCode() < 200 ||
                        response.statusCode() >= 300) {
                    showRequestError(
                            "The backend returned HTTP " +
                                    response.statusCode() + "."
                    );
                    return;
                }

                try {
                    JsonNode json = objectMapper.readTree(response.body());
                    String answer = json.path("answer").asText("");

                    if (answer.isBlank()) {
                        showRequestError(
                                "The backend returned an empty answer."
                        );
                        return;
                    }

                    removeThinkingMessage();
                    addMessage("JARVIS", answer);

                    // Speak the response without blocking JavaFX.
                    speechService.speak(SpeechTextCleaner.clean(answer));

                    finishRequest();

                } catch (Exception e) {
                    showRequestError(
                            "I received a response but couldn't read it."
                    );
                }
            });
        });
    }

    private void addMessage(String sender, String text) {

        Label senderLabel = new Label(sender);
        senderLabel.setStyle(
                "-fx-font-size: 10px;" +
                        "-fx-font-weight: bold;" +
                        "-fx-text-fill: " +
                        (sender.equals("YOU") ? "#7dd3fc" : "#5eead4") + ";"
        );

        Label content = new Label(text);
        content.setWrapText(true);
        content.setMaxWidth(620);
        content.setStyle(
                "-fx-text-fill: #e3edf9;" +
                        "-fx-font-size: 13px;" +
                        "-fx-line-spacing: 3px;"
        );

        VBox bubble = new VBox(6, senderLabel, content);
        bubble.setPadding(new Insets(12, 15, 12, 15));
        bubble.setMaxWidth(680);
        bubble.setStyle(
                "-fx-background-color: " +
                        (sender.equals("YOU") ? "#142a40" : "#101d2d") + ";" +
                        "-fx-background-radius: 12;" +
                        "-fx-border-color: " +
                        (sender.equals("YOU") ? "#214e70" : "#20344a") + ";" +
                        "-fx-border-radius: 12;"
        );

        HBox row = new HBox(bubble);
        row.setAlignment(
                sender.equals("YOU")
                        ? Pos.CENTER_RIGHT
                        : Pos.CENTER_LEFT
        );

        messages.getChildren().add(row);
        scrollToBottom();
    }

    private void removeThinkingMessage() {
        if (messages == null || messages.getChildren().isEmpty()) {
            return;
        }

        int lastIndex = messages.getChildren().size() - 1;
        messages.getChildren().remove(lastIndex);
    }

    private void showRequestError(String message) {
        removeThinkingMessage();
        addMessage("JARVIS", message);
        finishRequest();
    }

    private void finishRequest() {
        thinking = false;
        sendButton.setDisable(false);
        startIdleAnimation();
        input.requestFocus();
    }

    private void scrollToBottom() {
        if (chatScroll != null) {
            Platform.runLater(() -> chatScroll.setVvalue(1.0));
        }
    }


    private void initializeVoice() {

        voiceService = new VoiceService(
                null,

                // Voice command callback
                command -> Platform.runLater(() -> {

                    if ("__STOP_SPEAKING__".equals(command)) {
                        speechService.stop();
                        status.setText("Listening for Hey JARVIS");
                        return;
                    }

                    if (thinking) {
                        status.setText(
                                "Busy • Please wait for the current answer"
                        );
                        return;
                    }

                    input.setText(command);
                    sendMessage();
                }),

                // Voice status callback
                message -> Platform.runLater(() -> {

                    if (status != null && !thinking) {
                        status.setText(message);
                    }

                    if (stateText != null && !thinking) {
                        stateText.setText(message.toUpperCase());
                    }
                })
        );
        speechService.setOnSpeakingChanged(() -> {
            if (voiceService != null) {
                voiceService.setSpeaking(speechService.isSpeaking());
            }
        });

        voiceAvailable = true;

        status.setText("Starting offline voice...");
        stateText.setText("LOADING WAKE-WORD MODEL");

        voiceService.start();
    }

    @Override
    public void stop() {

        if (voiceService != null) {
            voiceService.close();
        }

        speechService.close();

        if (outerRotation != null) {
            outerRotation.stop();
        }

        if (innerRotation != null) {
            innerRotation.stop();
        }

        if (pulseAnimation != null) {
            pulseAnimation.stop();
        }

        if (orbitFade != null) {
            orbitFade.stop();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
