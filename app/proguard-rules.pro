# Gson / Models keep rules
-keep class com.abiramipaperstores.inventory.models.** { *; }

# Firebase
-keepattributes Signature, *Annotation*, EnclosingMethod
-keep class com.google.firebase.auth.** { *; }
-keep class com.google.firebase.firestore.** { *; }
-keep class com.google.firebase.messaging.** { *; }
-keep class com.google.android.gms.tasks.** { *; }

# Kotlin Coroutines
-keep class kotlinx.coroutines.** { *; }
