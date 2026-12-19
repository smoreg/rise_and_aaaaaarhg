# Room ships its own consumer rules.

# MediaPipe calls into its Java classes from native code and reads its options as protobufs.
-keep class com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }
-dontwarn com.google.mediapipe.**
-dontwarn com.google.protobuf.**

# MediaPipe logs through Flogger, which finds its caller by class name on the stack; renamed, it
# throws and the model does not load.
-keep class com.google.common.flogger.** { *; }
