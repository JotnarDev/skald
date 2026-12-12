# Skald: reglas de R8.

# WorkManager (lo trae Glance, el widget) crea su base de datos Room por reflexión
# (WorkDatabase_Impl): sin esto la versión optimizada se cierra al arrancar.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class androidx.work.impl.WorkDatabase_Impl { *; }
