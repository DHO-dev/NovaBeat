# NovaBeat — Studio de Création Musicale IA

NovaBeat est une application Android moderne (Kotlin & Jetpack Compose) de création musicale assistée par IA, avec synthétiseur audio polyphonique intégré, éditeur audio, catalogue social local, partage de fichiers `.wav`, mode hors-ligne et thèmes visuels personnalisables.

## Fonctionnalités principales

- **Studio IA :** Génération de pistes musicales complètes à partir de prompts, genres, ambiances et BPM. Vous pouvez également renseigner votre propre clé API Gemini (Google AI Studio) dans **Thèmes & Studio** afin de l'utiliser directement sur votre appareil sans inclure de secret dans le dépôt GitHub ni dans l'APK.
- **Éditeur Audio intégré :** Contrôle de l'égaliseur, réverbération, écho, brillance, boost de basses, découpage (trim) et fondu de sortie avec export WAV.
- **Catalogue & Partage social :** Découverte des titres populaires, likes, commentaires, publication locale et partage direct de l'audio `.wav` vers d'autres applications.
- **Mode Hors-Ligne :** Écoute et sauvegarde locale des pistes sur l'appareil (aucune connexion requise).
- **Thèmes personnalisables :** 5 palettes visuelles dynamiques, styles de visualiseur audio et nom d'artiste personnalisable.

## Structure du projet

- `app/` — Code source Android (Kotlin, Jetpack Compose, Room, Synthétiseur WAV, Firebase AI Logic).
- `.github/workflows/build-apk.yml` — Pipeline GitHub Actions pour compiler automatiquement l'APK.
- `gradle/` — Wrapper Gradle et catalogue de versions (`libs.versions.toml`).

## Pousser sur GitHub et obtenir l'APK

1. Initialisez et poussez le dépôt sur GitHub :
   ```bash
   git init
   git add .
   git commit -m "Initial commit: NovaBeat Android app"
   git branch -M main
   git remote add origin https://github.com/<votre-utilisateur>/<votre-depot>.git
   git push -u origin main
   ```
2. Une fois poussé sur la branche `main` (ou `master`), ouvrez l'onglet **Actions** de votre dépôt GitHub.
3. Sélectionnez le workflow **Build Android APK**, puis téléchargez l'artefact **`NovaBeat-APK`** contenant **`NovaBeat-debug.apk`**.
4. *(Optionnel)* Pour publier directement l'APK dans **Releases** sur GitHub, créez et poussez un tag de version :
   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```

## Compilation locale (optionnel)

```bash
./gradlew assembleDebug
```
L'APK généré se trouve dans `app/build/outputs/apk/debug/app-debug.apk`.
