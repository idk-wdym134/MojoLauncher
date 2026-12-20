package git.artdeell.mojo.rust;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Process;
import android.util.Log;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import java.io.File;
import java.util.Arrays;
import git.artdeell.mojo.R;

/** Launches the embedded Rust engine without starting the Java game pipeline. */
public final class HorizonAlphaLauncher {
    private HorizonAlphaLauncher() {}

    public static void showLaunchDialog(Activity activity) {
        if (Build.VERSION.SDK_INT < 28 ||
                !Arrays.asList(Build.SUPPORTED_ABIS).contains("arm64-v8a") ||
                !Process.is64Bit() ||
                !new File(activity.getApplicationInfo().nativeLibraryDir, "libhorizon_android.so").isFile()) {
            Toast.makeText(activity, R.string.horizon_alpha_unsupported, Toast.LENGTH_LONG).show();
            return;
        }

        new AlertDialog.Builder(activity)
                .setTitle(R.string.horizon_alpha_title)
                .setMessage(R.string.horizon_alpha_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.horizon_alpha_launch, (dialog, which) -> {
                    try {
                        Intent intent = new Intent();
                        intent.setClassName(activity, "dev.horizon.android.HorizonActivity");
                        activity.startActivity(intent);
                    } catch (RuntimeException error) {
                        Log.e("HorizonAlpha", "Cannot start native engine", error);
                        Toast.makeText(activity, R.string.horizon_alpha_failed, Toast.LENGTH_LONG).show();
                    }
                })
                .show();
    }
}
