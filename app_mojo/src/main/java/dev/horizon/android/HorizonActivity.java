/* MIT; upstream Horizon Android v0.7.7, adapted for Mojo. See bundled LICENSE.txt. */
package dev.horizon.android;

/** SAF result callback only. The native activity, UI and file operations stay Rust. */
public final class HorizonActivity extends android.app.NativeActivity {
    static { System.loadLibrary("horizon_android"); }
    @Override public java.io.File getFilesDir() {
        return HorizonAlphaDirectories.home(super.getFilesDir());
    }

    @Override public java.io.File getCacheDir() {
        return HorizonAlphaDirectories.home(super.getCacheDir());
    }

    private native void nativeDocumentResult(int request, int result, String uri);

    @Override protected void onActivityResult(int request, int result, android.content.Intent data) {
        super.onActivityResult(request, result, data);
        if (request != 4101) return;
        nativeDocumentResult(request, result,
                data == null || data.getData() == null ? null : data.getData().toString());
    }
}
