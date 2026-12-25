# Auro Design (औरो डिज़ाइन) — Mobile App Export Package

This package contains everything needed to run **Auro Design** as an installed Android app (PWA or real `.apk` file).

---

## Method 1: Install on Android in 60 Seconds (No PC / No Coding) — PWA
1. Unzip `auro_design_app.zip`.
2. Open **[https://app.netlify.com/drop](https://app.netlify.com/drop)** in Chrome.
3. Drag and drop the **`www`** folder onto the page.
4. Open the generated `https://...netlify.app` link on your Android phone in Chrome.
5. Tap the **"Install App"** button inside Auro Design (or Chrome menu `⋮` → **Add to Home screen / Install app**).
   - Installs with the custom **Auro Design** icon, runs full-screen without browser bars, and works offline!

---

## Method 2: Build a Real `.apk` File in the Cloud for FREE (No PC / No Android Studio)
1. Create a free repository on **[GitHub.com](https://github.com)** (e.g., `auro-design-app`).
2. Upload all files from this ZIP (keeping `.github/workflows/build-android-apk.yml`, `www/`, `package.json`, `capacitor.config.json`).
3. Go to the **Actions** tab in your GitHub repository → click **Build Auro Design Android APK** → wait ~3 minutes.
4. Download **`AuroDesign-Android-APK`** from the **Artifacts** section, unzip it, and install `app-debug.apk` on your Android phone!

*(Alternatively, after hosting `www` via Method 1, paste your Netlify URL into **[PWABuilder.com](https://www.pwabuilder.com)** to generate a signed Android `.apk` and Play Store `.aab` package in 1 click.)*

---

## Method 3: Build `.apk` / `.aab` Locally with Android Studio
Requires Node.js 18+ and Android Studio:
```bash
npm install
npx cap add android
npx cap sync android
npx cap open android
```
Inside Android Studio, choose **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
