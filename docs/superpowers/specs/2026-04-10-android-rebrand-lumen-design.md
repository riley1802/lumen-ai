# Android App Rebrand: Google AI Edge Gallery -> Lumen

## Context
The Android app was forked from Google's AI Edge Gallery. It needs to be rebranded as "Lumen" to match the desktop app and remove all Google-specific branding, TOS screens, and promotional content.

## Scope

### 1. Text & Strings (`app/src/main/res/values/strings.xml`)
- `app_name`: "Google AI Edge Gallery" -> "Lumen"
- `app_name_first_part`: "Google AI" -> "Lumen"
- `app_name_second_part`: "Edge Gallery" -> "" (empty, single-word brand)
- `app_intro`: "Explore a world of amazing on-device models from" -> "Your personal AI, running entirely on-device"
- `tos_dialog_title_app`: "Welcome to Google AI Edge Gallery" -> "Welcome to Lumen"

### 2. Android Manifest (`app/src/main/AndroidManifest.xml`)
- `android:label`: "Edge Gallery" -> "Lumen"

### 3. Welcome Screen (`app/src/main/java/com/google/ai/edge/gallery/ui/common/tos/AppTosDialog.kt`)
- Replace Google TOS/Privacy Policy text with: "Lumen runs AI models locally on your device. No data leaves your phone."
- Keep dialog structure and acceptance gate

### 4. Splash Screen (`app/src/main/res/drawable/splash_screen_animated_icon.xml`)
- Replace Google-colored animated vector (green/yellow circles) with a Lumen-branded placeholder
- Use current primary color (#0B57D0) for the placeholder design

### 5. App Icon
- Placeholder vector icon until user provides Gemini-generated artwork
- Update `ic_launcher_foreground.xml` with placeholder
- Update `ic_launcher_background.xml` color if needed

### 6. Logo in Top Bar (`app/src/main/res/drawable/logo.xml`)
- Replace with a simple Lumen logo vector

### 7. Remove Gemma Promo Screen
- Remove or disable `PromoScreenGm4` (Google Gemma 4 marketing content)
- Remove promo navigation entry from HomeScreen

### 8. Home Screen Title Animation (`app/src/main/java/com/google/ai/edge/gallery/ui/home/HomeScreen.kt`)
- Update animated title to display "Lumen" as single line instead of two-line "Google AI" / "Edge Gallery"
- Update intro text below title

## Out of Scope
- Java/Kotlin package names (`com.google.ai.edge.gallery`) -- internal, not user-visible
- `applicationId` (`com.google.aiedge.gallery`) -- changing would break device identity
- Color palette -- keeping existing Material 3 theme
- Feature functionality -- no behavior changes

## Files to Modify
1. `app/src/main/res/values/strings.xml` -- string resources
2. `app/src/main/AndroidManifest.xml` -- app label
3. `app/src/main/java/com/google/ai/edge/gallery/ui/common/tos/AppTosDialog.kt` -- welcome screen
4. `app/src/main/res/drawable/splash_screen_animated_icon.xml` -- splash icon
5. `app/src/main/res/drawable/logo.xml` -- top bar logo
6. `app/src/main/java/com/google/ai/edge/gallery/ui/home/HomeScreen.kt` -- home screen title
7. `app/src/main/java/com/google/ai/edge/gallery/ui/home/PromoScreenGm4.kt` -- remove promo
8. `app/src/main/res/drawable/ic_launcher_foreground.xml` -- app icon foreground
9. `app/src/main/res/values/ic_launcher_background.xml` -- app icon background color

## Verification
1. Build APK: `./gradlew :app:assembleDebug`
2. Install: `adb install app/build/outputs/apk/debug/app-debug.apk`
3. Verify: app opens showing "Lumen" branding, welcome screen says "Welcome to Lumen", no Google references visible, promo screen removed
