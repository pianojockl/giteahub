# Keep SMB/JCIFS classes if/when R8 is enabled.
# Room and Compose ship their own consumer rules.

# OkHttp/Conscrypt and kotlinx.serialization have consumer rules; keep
# java.beans-style annotations out warnings for slf4j-free builds if needed.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Markwon's optional SVG/GIF decoders reference libraries that are not bundled.
-dontwarn io.noties.markwon.image.svg.**
-dontwarn io.noties.markwon.image.gif.**
-dontwarn com.caverock.androidsvg.**
-dontwarn pl.droidsonroids.gif.**
