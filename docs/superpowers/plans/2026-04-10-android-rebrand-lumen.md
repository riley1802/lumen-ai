# Android Rebrand to Lumen - Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Rebrand the Android app from "Google AI Edge Gallery" to "Lumen", removing all Google branding and promotional screens.

**Architecture:** Surface-level rebrand: change all user-visible strings, icons, splash screen, welcome dialog, and remove Google promo screen. No package name or structural changes.

**Tech Stack:** Kotlin/Compose, Android XML resources, vector drawables

---

### Task 1: Update String Resources

**Files:**
- Modify: `app/src/main/res/values/strings.xml:28-31,177`

- [ ] **Step 1: Update app name and intro strings**

In `app/src/main/res/values/strings.xml`, change lines 28-31:

```xml
<!-- BEFORE -->
<string name="app_intro" translatable="false">Explore a world of amazing on-device models from</string>
<string name="app_name" translatable="false">Google AI Edge Gallery</string>
<string name="app_name_first_part" translatable="false">Google AI</string>
<string name="app_name_second_part" translatable="false">Edge Gallery</string>

<!-- AFTER -->
<string name="app_intro" translatable="false">Your personal AI, running entirely on-device</string>
<string name="app_name" translatable="false">Lumen</string>
<string name="app_name_first_part" translatable="false">Lumen</string>
<string name="app_name_second_part" translatable="false"></string>
```

- [ ] **Step 2: Update TOS dialog title string**

In the same file, find line 177:

```xml
<!-- BEFORE -->
<string name="tos_dialog_title_app" translatable="false">Welcome to Google AI Edge Gallery</string>

<!-- AFTER -->
<string name="tos_dialog_title_app" translatable="false">Welcome to Lumen</string>
```

- [ ] **Step 3: Commit**

```bash
git add app/src/main/res/values/strings.xml
git commit -m "rebrand: update app name strings to Lumen"
```

---

### Task 2: Update Android Manifest

**Files:**
- Modify: `app/src/main/AndroidManifest.xml:59`

- [ ] **Step 1: Change app label**

In `app/src/main/AndroidManifest.xml`, change line 59:

```xml
<!-- BEFORE -->
android:label="Edge Gallery"

<!-- AFTER -->
android:label="Lumen"
```

- [ ] **Step 2: Commit**

```bash
git add app/src/main/AndroidManifest.xml
git commit -m "rebrand: update manifest app label to Lumen"
```

---

### Task 3: Replace Welcome/TOS Dialog Content

**Files:**
- Modify: `app/src/main/java/com/google/ai/edge/gallery/ui/common/tos/AppTosDialog.kt:68-74`

- [ ] **Step 1: Replace Google TOS text with Lumen welcome message**

In `AppTosDialog.kt`, replace the MarkdownText content (lines 68-78):

```kotlin
// BEFORE
MarkdownText(
    "By using this app, you agree to the " +
      "[Google Terms of Service](https://policies.google.com/terms?hl=en-US).\n\n" +
      "To learn what information we collect and why, how we use it, " +
      "and how to review and update it, please review the " +
      "[Google Privacy Policy](https://policies.google.com/privacy?hl=en-US).\n\n" +
      "Your use of each model is subject to the applicable model license terms.",
    smallFontSize = true,
    textColor = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(top = 16.dp),
)

// AFTER
MarkdownText(
    "Lumen runs AI models locally on your device. No data leaves your phone.\n\n" +
      "Your use of each model is subject to the applicable model license terms.",
    smallFontSize = true,
    textColor = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(top = 16.dp),
)
```

- [ ] **Step 2: Commit**

```bash
git add app/src/main/java/com/google/ai/edge/gallery/ui/common/tos/AppTosDialog.kt
git commit -m "rebrand: replace Google TOS with Lumen welcome message"
```

---

### Task 4: Remove Gemma Promo Screen and gm4 Flag

**Files:**
- Modify: `app/src/main/java/com/google/ai/edge/gallery/ui/navigation/GalleryNavGraph.kt:190-248`
- Modify: `app/src/main/java/com/google/ai/edge/gallery/ui/home/HomeScreen.kt:167,373,389,428-441,468,476,622-644,647,666,827,853`

- [ ] **Step 1: Simplify the HomeScreen composable in GalleryNavGraph**

In `GalleryNavGraph.kt`, replace the entire composable block for `ROUTE_HOMESCREEN` (lines 190-248). Remove the PromoScreenGm4 logic and pass `gm4 = false`:

```kotlin
// Home screen.
composable(route = ROUTE_HOMESCREEN) {
    HomeScreen(
        modelManagerViewModel = modelManagerViewModel,
        tosViewModel = koinViewModel(),
        enableAnimation = enableHomeScreenAnimation,
        navigateToTaskScreen = { task ->
            pickedTask = task
            enableModelListAnimation = true
            navController.navigate(ROUTE_MODEL_LIST)
            firebaseAnalytics?.logEvent(
                GalleryEvent.CAPABILITY_SELECT.id,
                Bundle().apply { putString("capability_name", task.id) },
            )
        },
        onModelsClicked = { navController.navigate(ROUTE_MODEL_MANAGER) },
        modifier = modifier,
    )
}
```

- [ ] **Step 2: Remove the gm4 parameter from HomeScreen**

In `HomeScreen.kt`, remove `gm4: Boolean = false` from the HomeScreen function signature (line 167). Then replace all `if (gm4)` branches throughout the file to use the non-gm4 path (the `else` branch). The key changes:

- Line 373: Remove `if (gm4)` block, keep the `else` (AppTitle)
- Line 389: Remove `if (gm4)` block, keep the `else` content
- Lines 428-429: Use `horizontal = 40.dp, vertical = 48.dp` (non-gm4 values)
- Line 435: Remove `if (gm4)` block
- Line 440: Change `IntroText(enableAnimation = enableAnimation, gm4 = gm4)` to `IntroText(enableAnimation = enableAnimation)`
- Line 441: Remove `if (gm4)` block
- Line 468: Change `val grid = gm4` to `val grid = false`
- Line 476: Remove `gm4 = gm4` parameter
- Lines 622-644: Delete the `AppTitleGm4` function entirely
- Line 647: Change `IntroText(enableAnimation: Boolean, gm4: Boolean)` to `IntroText(enableAnimation: Boolean)`
- Line 666: Remove `if (gm4)` block, keep the `else` branch
- Line 827: Remove `gm4: Boolean = false` parameter from task list composable
- Line 853: Remove `if (gm4)` block

- [ ] **Step 3: Remove unused PromoScreenGm4 import from GalleryNavGraph**

In `GalleryNavGraph.kt`, remove line 84:
```kotlin
import com.google.ai.edge.gallery.ui.home.PromoScreenGm4
```

Also remove these imports that are no longer needed (used only by the promo animation):
```kotlin
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
```

(Only remove if they aren't used elsewhere in the file -- check first.)

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/google/ai/edge/gallery/ui/navigation/GalleryNavGraph.kt
git add app/src/main/java/com/google/ai/edge/gallery/ui/home/HomeScreen.kt
git commit -m "rebrand: remove Gemma promo screen and gm4 flag"
```

---

### Task 5: Update Home Screen Title Animation for Single-Word Brand

**Files:**
- Modify: `app/src/main/java/com/google/ai/edge/gallery/ui/home/HomeScreen.kt:545-618`

- [ ] **Step 1: Simplify AppTitle for single-word "Lumen"**

The current `AppTitle` composable renders two lines ("Google AI" + "Edge Gallery"). Since `app_name_second_part` is now empty, the second Box will render nothing, but the animation code is needlessly complex. Simplify the function to render a single animated line:

```kotlin
@Composable
private fun AppTitle(enableAnimation: Boolean) {
	val titleText = stringResource(R.string.app_name_first_part)
	val screenWidthInDp = LocalConfiguration.current.screenWidthDp.dp
	val fontSize = with(LocalDensity.current) { (screenWidthInDp.toPx() * 0.12f).toSp() }
	val titleStyle = homePageTitleStyle.copy(fontSize = fontSize, lineHeight = fontSize)

	Box(modifier = Modifier.clearAndSetSemantics {}) {
		var delay = ANIMATION_INIT_DELAY
		if (enableAnimation) {
			SwipingText(
				text = titleText,
				style = titleStyle,
				color = MaterialTheme.customColors.appTitleGradientColors[1],
				animationDelay = delay,
				animationDurationMs = TITLE_FIRST_LINE_ANIMATION_DURATION,
			)
			delay += (TITLE_FIRST_LINE_ANIMATION_DURATION * 0.3).toLong()
		}
		RevealingText(
			text = titleText,
			style = titleStyle.copy(
				brush = linearGradient(colors = MaterialTheme.customColors.appTitleGradientColors)
			),
			animationDelay = if (enableAnimation) delay else 0,
			animationDurationMs = if (enableAnimation) TITLE_FIRST_LINE_ANIMATION_DURATION else 0,
		)
	}
}
```

- [ ] **Step 2: Commit**

```bash
git add app/src/main/java/com/google/ai/edge/gallery/ui/home/HomeScreen.kt
git commit -m "rebrand: simplify title animation for single-word Lumen brand"
```

---

### Task 6: Replace Splash Screen Icon

**Files:**
- Modify: `app/src/main/res/drawable/splash_screen_animated_icon.xml`

- [ ] **Step 1: Replace the Google-colored animated splash icon**

Replace the entire file with a simple Lumen-branded placeholder -- a glowing circle in the app's primary color:

```xml
<?xml version="1.0" encoding="utf-8"?>
<animated-vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt">
  <aapt:attr name="android:drawable">
    <vector
        android:width="432dp"
        android:height="432dp"
        android:viewportHeight="432"
        android:viewportWidth="432">
      <group
          android:name="lumen_icon"
          android:translateX="216"
          android:translateY="216">
        <!-- Outer glow ring -->
        <path
            android:name="outer_ring"
            android:fillAlpha="0.15"
            android:fillColor="#0B57D0"
            android:pathData="M0,-120 C66.27,-120 120,-66.27 120,0 C120,66.27 66.27,120 0,120 C-66.27,120 -120,66.27 -120,0 C-120,-66.27 -66.27,-120 0,-120Z"/>
        <!-- Inner circle -->
        <path
            android:name="inner_circle"
            android:fillColor="#0B57D0"
            android:pathData="M0,-72 C39.76,-72 72,-39.76 72,0 C72,39.76 39.76,72 0,72 C-39.76,72 -72,39.76 -72,0 C-72,-39.76 -39.76,-72 0,-72Z"/>
        <!-- Light burst / star -->
        <path
            android:name="light_burst"
            android:fillColor="#FFFFFF"
            android:pathData="M0,-36 L8,-8 L36,0 L8,8 L0,36 L-8,8 L-36,0 L-8,-8Z"/>
      </group>
    </vector>
  </aapt:attr>
</animated-vector>
```

- [ ] **Step 2: Commit**

```bash
git add app/src/main/res/drawable/splash_screen_animated_icon.xml
git commit -m "rebrand: replace Google splash icon with Lumen placeholder"
```

---

### Task 7: Replace Logo in Top Bar

**Files:**
- Modify: `app/src/main/res/drawable/logo.xml`

- [ ] **Step 1: Replace logo.xml with Lumen logo**

Replace the entire file with a simple Lumen logo -- a light burst / star matching the splash screen motif:

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
  <!-- Light burst / star -->
  <path
      android:fillColor="#0B57D0"
      android:pathData="M12,2 L14,10 L22,12 L14,14 L12,22 L10,14 L2,12 L10,10Z"/>
  <!-- Inner dot -->
  <path
      android:fillColor="#FFFFFF"
      android:pathData="M12,9.5 C13.38,9.5 14.5,10.62 14.5,12 C14.5,13.38 13.38,14.5 12,14.5 C10.62,14.5 9.5,13.38 9.5,12 C9.5,10.62 10.62,9.5 12,9.5Z"/>
</vector>
```

- [ ] **Step 2: Commit**

```bash
git add app/src/main/res/drawable/logo.xml
git commit -m "rebrand: replace logo with Lumen light burst icon"
```

---

### Task 8: Update Home Screen Intro Text

**Files:**
- Modify: `app/src/main/java/com/google/ai/edge/gallery/ui/home/HomeScreen.kt` (IntroText function)

- [ ] **Step 1: Simplify IntroText to remove LiteRT/Gemma references**

After removing the `gm4` parameter in Task 4, the IntroText function should just show the app_intro string without the LiteRT community link:

```kotlin
@Composable
private fun IntroText(enableAnimation: Boolean) {
	val progress =
		if (!enableAnimation) {
			1f
		} else {
			rememberDelayedAnimationProgress(
				initialDelay = TITLE_SECOND_LINE_ANIMATION_START,
				animationDurationMs = CONTENT_COMPOSABLES_ANIMATION_DURATION,
				animationLabel = "intro text animation",
			)
		}

	Text(
		stringResource(R.string.app_intro),
		style = MaterialTheme.typography.bodyMedium,
		modifier =
			Modifier.graphicsLayer {
				alpha = progress
				translationY = (CONTENT_COMPOSABLES_OFFSET_Y.dp * (1 - progress)).toPx()
			},
	)
}
```

- [ ] **Step 2: Commit**

```bash
git add app/src/main/java/com/google/ai/edge/gallery/ui/home/HomeScreen.kt
git commit -m "rebrand: simplify intro text, remove LiteRT/Gemma references"
```

---

### Task 9: Build, Install, and Verify

**Files:** None (verification only)

- [ ] **Step 1: Build the debug APK**

```bash
cd "/home/rileyt/Instance ai/Android/src"
ANDROID_HOME=/home/rileyt/Android/Sdk ./gradlew :app:assembleDebug
```

Expected: BUILD SUCCESSFUL

- [ ] **Step 2: Install on device**

```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

Expected: Success

- [ ] **Step 3: Clear app data and launch**

```bash
adb shell pm clear com.google.aiedge.gallery
adb shell am start -W -n com.google.aiedge.gallery/com.google.ai.edge.gallery.MainActivity
```

Expected: App launches without crash

- [ ] **Step 4: Verify branding**

Check these items on the device:
- App name in launcher shows "Lumen"
- Splash screen shows blue circle/star, not Google colors
- Welcome dialog title says "Welcome to Lumen"
- Welcome dialog body mentions local AI, no Google links
- Home screen title animates "Lumen" as single word
- Intro text says "Your personal AI, running entirely on-device"
- Top bar shows Lumen logo and "Lumen" text
- No Gemma promo screen appears
- No "Google" text visible anywhere

- [ ] **Step 5: Check for crash**

```bash
adb logcat -d -t 100 | grep -iE "FATAL|AndroidRuntime" | grep -v bluetooth
```

Expected: No crash output

- [ ] **Step 6: Commit verification pass**

No code changes -- verification only.
