# MacBook Pro M5 (Apple Silicon ARM64) Migration Guide

## 1. Project Description
TypeLoop — Android Kotlin InputMethodService (IME) keyboard app (Gradle Kotlin DSL).

## 2. Supported Operating Systems
macOS (Apple Silicon ARM64), Linux.

## 3. Python Version
Python 3.11–3.12 (where applicable)

## 4. Node.js Version
Node.js 20+ LTS (where applicable)

## 5. Dependencies
Stack: Android Studio (ARM64 macOS), JDK 17+, Android SDK. See repository `package.json`, `requirements.txt`, `pom.xml`, or `build.gradle.kts`.

## 6. Installation Commands
Install Python dependencies in `.venv` (`pip install -r requirements.txt`) and/or Node dependencies (`npm install`) as present.

## 7. Environment Configuration
Copy `.env.example` (if present) to `.env` and set required API keys/DB credentials locally.

## 8. Database Setup
See `docker-compose.yml` or Prisma/SQL config if present; otherwise file-based/none.

## 9. Docker Requirements
Use Docker Desktop for Apple Silicon ARM64 if `Dockerfile` / `docker-compose.yml` is present.

## 10. Hardware Requirements
Apple Silicon MacBook Pro M5 (8+ GB RAM). For `colab_oswald_sam_allson`, ROS 2/Gazebo requires Linux VM or Docker.

## 11. Model Download Instructions
YOLOv8 / Gemini APIs where applicable (no large weights stored locally).

## 12. Execution Commands
Follow `README.md` in repository root.

## 13. Testing Commands
Run `pytest`, `npm test`, `mvn test`, or `./gradlew test` depending on stack.

## 14. Known Migration Limitations
No NVIDIA CUDA on MacBook Pro M5 (use PyTorch `mps`/CPU for Python CV/ML; use Linux ARM64 VM/Docker for ROS 2 in `colab_oswald_sam_allson`).
