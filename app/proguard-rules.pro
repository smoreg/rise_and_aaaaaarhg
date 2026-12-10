# Room ships its own consumer rules.

# MediaPipe calls into its Java classes from native code and reads its options as protobufs.
-keep class com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }
-dontwarn com.google.mediapipe.**
-dontwarn com.google.protobuf.**
