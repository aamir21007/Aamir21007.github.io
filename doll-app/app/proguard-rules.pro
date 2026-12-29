# Readable crash reports matter more than a few kilobytes.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# The speech library looks these up by their names.
-keep class com.k2fsa.sherpa.onnx.** { *; }
