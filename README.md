# RecallBox — AI Personal Knowledge Management System

![Java](https://img.shields.io/badge/Java-Spring%20Boot-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![React](https://img.shields.io/badge/React-Vite-61DAFB?style=flat-square&logo=react&logoColor=black)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-pgvector-4169E1?style=flat-square&logo=postgresql&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Render-2496ED?style=flat-square&logo=docker&logoColor=white)

RecallBox is an AI-powered Personal Knowledge Management (PKM) web app that lets you save resources, generate automatic AI summaries, organize collections, and chat with a knowledge assistant grounded in your saved content.

**Live Demo:** [recall-box-ai-knowlege-vault.vercel.app](https://recall-box-ai-knowlege-vault.vercel.app)

#### Features
- Save links & notes with automatic content extraction and AI summarization
- Semantic search & RAG-powered Knowledge Assistant chat grounded in your vault
- Dual AI provider mode: **100% offline locally with Ollama** or **free cloud mode with Gemini**
- Google OAuth 2.0 sign-in + JWT & secure refresh-token cookies
- Collections, Favorites, and conversation history

## Screenshots
![Knowledge Assistant](docs/images/assistant.png)

## Architecture & Tech Stack
- **Frontend:** React, Vite, Tailwind CSS (deployed on **Vercel**)
- **Backend:** Java Spring Boot, Flyway migrations, Spring Security (containerized with **Docker**, deployed on **Render**)
- **Database:** **Neon PostgreSQL** with `pgvector` and dual partial HNSW indexes (768 dims for Ollama, 1536 dims for Gemini)
- **AI Providers (`AI_PROVIDER`):**
  - Local (`ollama`): `qwen3.5:4b` + `nomic-embed-text`
  - Cloud (`gemini`): `gemini-3.5-flash-lite` + `gemini-embedding-001`

## Run Locally (100% Offline with Ollama)
1. **Start Ollama** and pull the models:
   ```bash
   ollama pull qwen3.5:4b
   ollama pull nomic-embed-text
