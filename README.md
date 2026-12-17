# JARVIS – AI-Powered Desktop Assistant

JARVIS is a personal AI-powered desktop assistant built with **Java, Spring Boot, JavaFX, and Python**. It combines conversational AI, voice interaction, and desktop automation in a standalone Windows desktop application.

## Features

- AI-powered conversations using Ollama and Groq.
- JavaFX desktop interface with an animated visualizer and chat interface.
- Voice interaction and speech processing.
- Text-to-speech integration.
- Voice interruption using a custom STOP keyword detector.
- Desktop application control, including opening applications such as Notepad, Calculator, File Explorer, and Task Manager.
- Website launching through voice commands.
- Local AI inference using Ollama.

## Project Structure

```text
jarvis-ai-assistant/
│
├── jarvis/
│   ├── src/
│   ├── pom.xml
│   └── mvnw.cmd
│
├── jarvis-desktop/
│   ├── src/
│   │   └── main/
│   │       ├── java/
│   │       └── resources/
│   │
│   ├── python/
│   │   ├── stop_detector.py
│   │   ├── stop_keywords.txt
│   │   ├── requirements.txt
│   │   └── models/
│   │
│   └── pom.xml
│
└── README.md
```

## Technologies Used

| Technology | Purpose |
|---|---|
| Java 21 | Core application development |
| Spring Boot | Backend and REST APIs |
| JavaFX | Desktop user interface |
| Maven | Dependency and build management |
| Ollama | Local AI inference |
| Qwen 2.5 3B | Local language model |
| Groq API | Cloud AI and speech processing |
| Python | STOP keyword detection |
| Sherpa-ONNX | Offline keyword spotting |

## Prerequisites

Install the following before running the project:

1. Java Development Kit (JDK) 21
2. Python (a compatible version for the supplied Python dependencies)
3. Maven (for the desktop module)
4. Ollama
5. Git

You will also need API credentials for the cloud services you choose to use.

## AI Configuration

JARVIS supports local AI through Ollama and cloud AI through Groq.

### Ollama Setup

1. Install Ollama from [ollama.com](https://ollama.com/).
2. Download the model:

```powershell
ollama pull qwen2.5:3b
```

3. Ensure Ollama is running.

The backend configuration uses:

```properties
jarvis.ai.provider=ollama
jarvis.ai.ollama.base-url=http://localhost:11434
jarvis.ai.ollama.model=qwen2.5:3b
```

### Groq Configuration

Set the following environment variable:

```text
GROQ_API_KEY=your_groq_api_key
```

The backend configuration also contains Groq model settings.

## Environment Variables

Configure the required API keys as Windows environment variables.

| Variable | Purpose |
|---|---|
| `GROQ_API_KEY` | Groq AI and transcription integration |
| `DEEPGRAM_API_KEY` | Speech-related cloud services |

Never commit real API keys or other credentials to GitHub.

## Python STOP Detector Setup

The desktop application uses a Python-based STOP keyword detector.

Open PowerShell and navigate to the desktop module:

```powershell
cd jarvis-desktop
```

Create a virtual environment:

```powershell
python -m venv python/.venv
```

Activate it:

```powershell
.\python\.venv\Scripts\Activate.ps1
```

Install dependencies:

```powershell
pip install -r python/requirements.txt
```

### Model Setup

Place the compatible Sherpa-ONNX keyword spotting model inside:

```text
jarvis-desktop/python/models/
```

The expected model directory is:

```text
sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01
```

The model files are intentionally excluded from Git because of their size.

## Running the Application

The project consists of two modules: the Spring Boot backend and the JavaFX desktop application.

### 1. Start the Backend

Open PowerShell:

```powershell
cd jarvis
.\mvnw.cmd spring-boot:run
```

The backend runs on:

```text
http://localhost:8080
```

### 2. Start the Desktop Application

Open another PowerShell window:

```powershell
cd jarvis-desktop
mvn javafx:run
```

The JARVIS desktop application should now launch and connect to the backend.

**Important:** Start the backend before launching the desktop application.

## Important Notes

- The project is currently designed for Windows.
- Ollama must be running when using the local AI provider.
- Cloud-based features require an internet connection and valid API credentials.
- Python dependencies must be installed in the desktop module's virtual environment.
- The STOP detector model and Python virtual environment are not included in the Git repository.
- Do not upload API keys, credentials, or private configuration files.

## Author

**Anshul Kirti**

- GitHub: [@anshulkirti45](https://github.com/anshulkirti45)

---

*JARVIS is an ongoing personal project. Features and capabilities are continuously being developed and improved.*