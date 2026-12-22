# Liquid Glass Launcher

A smooth, lag-free Android home screen launcher featuring a translucent **Liquid Glass UI** aesthetic, animated icons, water drop touch effects, multi-layer **Depth Wallpapers & Depth Clock**, **Depth Lockscreen**, and **Liquid Glass Notifications** — with **no app drawer** (pure home screen pages + dock + glass folders).

## Download APK

**[⬇️ Download LiquidGlassLauncher.apk (4.2 MB)](https://github.com/nischaymagre28-commits/liquid-glass-launcher/raw/main/releases/LiquidGlassLauncher.apk)**

- **Compatibility:** Android 5.0 (API 21) – Android 15/16 (API 35+)
- **Package:** `com.liquidglass.launcher`
- **Version:** `1.0.0`

## Features

- **Liquid Glass UI & Signature Icons**
  - Frosted translucent glass surfaces with iridescent rainbow refractive rims, specular highlights, and caustic shadows
  - 6 icon styles: *Crystal Clear*, *Aqua Jelly* (surface water droplets), *Prism Rainbow*, *Frosted Pebble*, *Wavy Orb*, *Original + Glass*
  - Optional signature 3D glass art icons for popular apps + real-time procedural glass styling for every other installed app
  - Iridescent **Rainbow Search Pill** with instant app search, live calculator (`24*8`), and web search
- **Home Screen Only (No App Drawer)**
  - Multi-page horizontal home workspace with customizable grid (`4×4` to `5×6`), floating Glass Dock (`3–5` apps), Glass Folders, rename, pin/unpin, and hide apps
- **Smooth Animations (60/120fps)**
  - Off-thread icon rendering + LRU cache + `Performance Mode` (*Ultra Smooth*, *Max Glass FX*, *Low-RAM Saver*)
  - **Animated Icons:** *Combo All*, *Live Ambient* (float/breathe + specular glint), *Jumping Bounce*, *Sliding Cascade*, *Jelly Squash*, *Tilt 3D*
  - **9 Scrolling Effects:** *Parallax Glass*, *Depth Scale*, *Liquid Wave*, *Cube 3D*, *Stack Card*, *Accordion*, *Zoom Out*, *Rotate Glass*, *Classic Slide*
  - **Water Drop FX:** *Crystal Ripple*, *Splash Droplets*, *Prism Ring*, *Liquid Trail*
- **Depth Wallpaper, Depth Clock & Depth Lockscreen**
  - 6 built-in layered depth themes + custom gallery photo + system wallpaper mode
  - Multi-layer gyroscope/tilt parallax, scroll parallax, and floating glass bubbles
  - 6 Depth Clock styles (*Liquid Bold*, *Glass Outline*, *Analog Crystal*, *Minimal Tall*, *Dual Glass Pill*, *Neon Prism*) layered behind the foreground glass wave
  - Full-screen **Depth Lockscreen** with glass notifications, Flashlight/Camera shortcuts, swipe-up water-drop unlock, and optional screen-wake companion service
- **Liquid Glass Notifications & Control Center**
  - Real `NotificationListenerService` with floating translucent glass banners, Notification Center panel, live icon badges, and built-in **Test Glass Notif** preview
  - Quick Control Center with Wi-Fi, Bluetooth, real Flashlight toggle, Media Volume slider, Depth Lock, and Theme Switcher
- **Liquid Glass Studio Settings**
  - 50+ customization options accessible via the top-right gear button

## Setup After Installing

1. Install `LiquidGlassLauncher.apk` on your Android device (enable *Install unknown apps* if prompted).
2. Open **Liquid Glass** → tap the top-right `⚙` (**Liquid Glass Studio**) → tap **Set Default Home** and select **Liquid Glass**.
3. Optionally grant **Notification Access** inside Settings to show live glass notification banners, badges, and lockscreen cards.

## Build From Source

```bash
gradle assembleRelease
```

Requires JDK 17+, Gradle 8.8+, and Android SDK 35. Output APK: `app/build/outputs/apk/release/app-release.apk`.
