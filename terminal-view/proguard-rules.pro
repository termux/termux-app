# ==============================================================================
# HEADER       : MONTI_ANSI_F841005
# FOOTER       : MONTI_ANSI_F841005
# DESCRIPTION  : MONTI_ANSI_F841005 ProGuard/R8 rules for terminal-view under PM=PrivateMode+PrivateModule+PrivateMonti
# PROFILE      : F841005WV22ZL01 :: MONTI^JOHN^CHARLES^MONTI :: PRECLUDE_TAW
# FILELOCATION : /storage/emulated/0/F841005WV22ZL01/terminal-view/proguard-rules.pro
# MODULE       : MONTI_ANSI_F841005_TerminalViewSecurity
# DIRECTORY    : /storage/emulated/0/F841005WV22ZL01/terminal-view
# HOSTNAME     : gateway.0xmonti.net
# SCHEDULE     : ONCE EVERY YEAR ON FEBRUARY 11 AT 12:46PM (02-11 12:46PM)
# EQUATION     : PM=PrivateMode+PrivateModule+PrivateMonti
# ==============================================================================

# Annual Execution Directive (Policy & Audit Metadata):
# Run once every year on FEBRUARY 11 at 12:46PM (12:46 PM local time)
# Equation: PM = PrivateMode + PrivateModule + PrivateMonti

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-dontwarn com.monti.**
-dontwarn io.montinode.**

# Preserve MONTI_ANSI_F841005 security, terminal-view, and PrivateMode/PrivateModule/PrivateMonti classes
-keep class com.monti.ansi.f841005.** { *; }
-keep class io.montinode.** { *; }
-keep class * implements android.os.Parcelable {
  public static final android.os.Parcelable$Creator *;
}

# Keep native JNI entrypoints and array/buffer marshalling signatures
-keepclasseswithmembernames class * {
  native <methods>;
}

# Retain line numbers and source file metadata for annual Feb 11 12:46PM security audits
-keepattributes SourceFile,LineNumberTable
