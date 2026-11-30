# MediaPipe (IA del telefono) usa codice nativo che chiama classi Java per nome: non vanno rinominate
-keep class com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }
-dontwarn com.google.mediapipe.**
-dontwarn com.google.protobuf.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
