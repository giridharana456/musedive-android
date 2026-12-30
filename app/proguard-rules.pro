# The release APK gate checks these entry points and constructors after shrinking.
# Preserve their definitions, without keeping the rest of CameraX, ZXing or the app.
-keep class androidx.camera.camera2.Camera2Config$DefaultProvider { public <init>(); public *** getCameraXConfig(...); }
-keep class androidx.camera.view.PreviewView { public <init>(android.content.Context); public void setController(...); }
-keep class androidx.camera.view.LifecycleCameraController { public <init>(android.content.Context); public void bindToLifecycle(...); }
-keep class androidx.camera.view.CameraController { <init>(android.content.Context); public void setImageAnalysisAnalyzer(...); }
-keep class com.google.zxing.qrcode.detector.Detector { public <init>(...); public *** detect(...); }
-keep class com.google.zxing.qrcode.decoder.Decoder { public <init>(); public *** decode(...); }
-keep class gg.neighbor.musedive.ui.QrCameraKt { *** QrCamera(...); *** scan(...); }
-keep class gg.neighbor.musedive.ui.QrPairingKt { *** PairingScreen(...); *** ScanPairing(...); }
-keep class gg.neighbor.musedive.ui.QrDecoder { <init>(); byte[] decode(...); }
-keep class gg.neighbor.musedive.pairing.PairingImport { <init>(); *** importBytes(...); }
-keep class gg.neighbor.musedive.core.pairing.PairingFile { <init>(); *** parse(...); }
-keep class gg.neighbor.musedive.core.pairing.PairingCheck { <init>(); *** verify(...); }
-keep class gg.neighbor.musedive.link.PairingStore { <init>(android.content.Context); boolean saveNew(...); }
-keep class gg.neighbor.musedive.core.pairing.WindowsTransfer { <init>(); *** open(...); }
-keep class gg.neighbor.musedive.ui.WindowsFileButtonKt { *** WindowsFileButton(...); }
