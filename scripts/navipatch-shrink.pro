# 내비 패치: keep only the parts of dexlib2 / guava that com.github.shariest.g70.navipatch reaches (scripts/build.py, dashboard).
-keep class com.github.shariest.g70.navipatch.** { *; }
-dontobfuscate
-dontoptimize
-ignorewarnings
