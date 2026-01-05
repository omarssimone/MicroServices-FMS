# Step 7 - RAG Implementation with GROQ + Ollama

### AI Configuration (100% FREE)
- **Chat Model**: GROQ (Llama 3.3 70B) - cloud
- **Embedding Model**: Ollama (nomic-embed-text) - local, lightweight (274 MB)
- **Vector Store**: PostgreSQL + pgvector

---

## Prerequisites - Required Installations

### 1. Install Ollama

**Windows:**
```powershell
# Method 1: winget (recommended)
winget install Ollama.Ollama

# Method 2: Manual download
# Go to https://ollama.com/download
# Download and install OllamaSetup.exe
```

**macOS:**
```bash
brew install ollama
```

**Linux:**
```bash
curl -fsSL https://ollama.com/install.sh | sh
```

### 2. Download Embeddings Model

**After Ollama installation:**
```powershell
# Windows (if winget didn't add to PATH)
& "$env:LOCALAPPDATA\Programs\Ollama\ollama.exe" pull nomic-embed-text

# Or if ollama is in PATH
ollama pull nomic-embed-text
```

**Verify installation:**
```powershell
ollama list
# Expected output:
# NAME                       ID              SIZE      MODIFIED
# nomic-embed-text:latest    0a109f422b47    274 MB    ...
```
