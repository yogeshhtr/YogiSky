# Yogi Sky 🔭

<img src="icon_preview.png" width="120" align="right" />

**Point your phone at the sky and see what's there.** Stars, planets, the Moon and constellations are calculated
live on the phone with real astronomy, fully offline. It has no ads, and the only permission is an optional location
request; you can choose a city instead.

## 🔭 Sky
* **Point mode**: the phone's motion sensors (rotation vector, corrected for magnetic declination) turn the screen
  into a window onto the sky. **Drag mode** lets you look around with a finger instead.
* About **90 bright stars** in their real colours, sized by brightness, plus **16 constellation figures**: Orion, Big
  Dipper, Cassiopeia, Scorpius, Southern Cross, Cygnus, Leo, the Summer Triangle…
* **All 7 planets** with their names, the **Sun**, and the **Moon drawn in its real phase**.
* The horizon, N/NE/E… compass points, and a sky colour that follows the Sun (day, twilight, night).
* **Point the centre circle** at a dot to identify it, or **tap** any dot for its full card.
* **Pinch to zoom**; more star names appear when zoomed in.
* **🎯 Find**: choose anything and an arrow guides you to it.
* **⏱ Time travel**: −1 h, +1 h, +1 day, or back to now.
* **🔴 Night mode** turns everything red, so your eyes stay dark-adapted.

## 🌙 Tonight
* **The Moon**: phase picture, % lit, age, moonrise and moonset, and where it is now.
* **The Sun**: sunset, when it gets **fully dark** (Sun 18° below the horizon) and sunrise.
* **Planets**: up now or rise time, direction, set time, and a **✅ good tonight** mark when a planet is well placed
  after dark.
* **Bright stars up now**, with their direction and height.

## ✨ Explore
Search the planets, constellations and stars. Each one has a fact, its distance, rise/set times and a **Find it**
button.

## How the maths works
| Object | Method | Accuracy |
|---|---|---|
| Planets | JPL Keplerian elements (1800–2050), solving Kepler's equation, minus Earth's position | a few arc-minutes |
| Sun | Standard low-precision solar formula | ~0.01° |
| Moon | Main periodic terms + parallax correction | ~0.3° |
| Stars | J2000 positions + sidereal time | ~0.3° (precession ignored) |
| Rise / set | 10-minute search over 24 h with interpolation (refraction included) | ~1 minute |

Checked against the real sky:
* the Sun's position on 22 Nov 2026
* the Moon nearing full on 24 Nov 2026
* Polaris standing 27° above Kathmandu, its latitude

## Building
Put this folder in its own GitHub repository. **Actions** then builds **YogiSky.apk** (Release `vNN`). Package
`com.yogi.sky`. Kotlin, Android 5.0+, only AndroidX core and appcompat.
