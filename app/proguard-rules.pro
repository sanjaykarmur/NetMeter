# NetMeter release shrinking rules.
# Room, WorkManager, Compose and Navigation ship their own consumer rules.

# Keep the WorkManager worker so it can be instantiated by class name after obfuscation.
-keep class com.matrix.netmeter.data.archive.ArchiveWorker { <init>(...); }

# Keep line numbers for readable crash reports (no crash data ever leaves the device).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
