# OpenDrive reaches the car's own classes by name (reflection), and the car's apps can reach
# OpenDrive's services and receivers. Keep all of OpenDrive's own code and names as written;
# the optimiser still slims and speeds up the libraries (the screen toolkit), which is where the gain is.
-dontobfuscate
-keep class io.github.opendrive.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
# the car's own classes exist only on the car
-dontwarn android.hardware.bydauto.**
-dontwarn com.byd.**
