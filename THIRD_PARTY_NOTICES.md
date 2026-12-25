# Third-Party Notices & Open-Source Attribution

Facebook Glass is an independent LSPosed module designed for `com.facebook.katana`.
Its visual architecture and mathematical shader approach were informed by the
following open-source projects, all respected under their original licenses:

1. **InstaGlass (`maciasdav/InstaGlass`)**
   - License: MIT License
   - Inspiration: Floating Liquid Glass capsule layout, companion live-preview UX,
     scroll-aware shrink/hide behavior, and non-destructive LSPosed overlay pattern.

2. **WhatsApp Glass (`sandip_mods/whatsappglass`)**
   - License: MIT License
   - Inspiration: Adapting David Macias's Liquid Glass capsule concepts and border
     reflections to complex messaging/social apps on rooted Android 13+/14+ devices.

3. **AndroidLiquidGlass / Backdrop (`Kyant0/backdrop`)**
   - License: Apache License 2.0
   - Reference: AGSL (`RuntimeShader`) rounded-box signed distance field (SDF)
     refraction, edge chromatic dispersion, and specular Fresnel rim lighting concepts.

4. **Xposed Bridge API (`de.robv.android.xposed:api:82`)**
   - License: Apache License 2.0
   - Used as a `compileOnly` dependency for LSPosed runtime compatibility.

No proprietary Facebook code or closed-source assets are included in this repository.
All AGSL shader code, Kotlin hooks, view heuristics, and Jetpack Compose UI in this
project were written cleanly from scratch.
