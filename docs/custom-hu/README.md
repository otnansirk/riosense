# Custom Boot Logo & Dynamic Logo — Nakamichi Saga NA3102i

OEM-style startup assets for the **Nakamichi Saga NA3102i** Android Head Unit, color-matched to RioSense's **Deep Obsidian (`#050507`)** background for a seamless transition from ignition to the RioSense dashboard.

## Folder Structure

- [`boot-logo/`](boot-logo/) — Static boot splash images (uncompressed **24-bit RGB `.bmp`**, no alpha channel) for **Set boot logo**.
- [`dynamic-logo/`](dynamic-logo/) — Android boot animations (`bootanimation_*.zip`, **Store / compression level 0**, Unix LF `desc.txt`, no macOS metadata) for **Setting dynamic Logo**.
- [`preview/`](preview/) — H.264 `.mp4` videos (`1280x720` @ 30fps, 7s) for previewing the animations on your computer or phone. **Do not copy `preview/` onto the Head Unit.**

## Choosing the Right Resolution

Each emblem (**Kia Modern**, **Kia Classic**, and **RioSense**) is provided in two screen resolutions:

1. **`1024x600`** — Standard panel resolution for most Nakamichi Saga NA3102i units (check stock filenames on the HU, e.g. `bootanimation1024x600.zip`).
2. **`1280x720`** — For 720p HD panels (e.g. if stock files use `1280x720`).

Always pick the exact resolution that matches your Head Unit screen so the logo is neither stretched nor cropped.

## Installation on Nakamichi Saga

1. Pick your `.bmp` from `boot-logo/` and `.zip` from `dynamic-logo/` matching your preferred logo and HU resolution (for example, `kia_modern_1024x600.bmp` and `bootanimation_riosense_1024x600.zip`).
2. Copy both files to **`sdcard/Download`** on the Head Unit's internal storage (or to the root of a USB flash drive).
3. **Static Boot Logo:**
   - Open **Factory / Car Settings → CUSTOM → Set boot logo** on the HU.
   - Select your `.bmp` file and tap **Boot Logo** at the bottom until the confirmation prompt appears.
4. **Dynamic Boot Animation:**
   - Open **Setting dynamic Logo → CUSTOM** on the HU.
   - Select your `bootanimation_*.zip` file and apply/save it.
   - *(Note: If your HU firmware only detects `bootanimation.zip`, rename your chosen `.zip` to `bootanimation.zip` when copying it to the HU.)*

## Seamless Single-Logo Transition Tip

To avoid showing duplicate logos during startup:
- Open **RioSense → Settings → General** and turn **OFF** **"Startup splash logo"**.
- The ignition sequence will flow seamlessly on the same `#050507` Obsidian backdrop: **Static Boot Logo (`.bmp`) → Dynamic Boot Animation (`.zip`) → RioSense Dashboard**.
