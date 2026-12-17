
package com.anshul.jarvis.desktop;

import java.nio.file.Path;

public class WhisperTest {

    public static void main(String[] args) {
        WhisperService whisper = new WhisperService();

        try {
            String result = whisper.transcribe(
                    Path.of("D:\\Jarvis\\whisper\\jarvis-test.wav")
            );

            System.out.println("Recognized text:");
            System.out.println(result);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
