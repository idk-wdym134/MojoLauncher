package git.artdeell.mojo.diagnostics;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.graphics.Typeface;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import git.artdeell.mojo.R;
import java.io.IOException;
import java.io.OutputStream;

/** Separate optional screen; does not modify the game UI or the existing logger. */
public final class DiagnosticsActivity extends AppCompatActivity {
    private static final int EXPORT = 42794;
    private Button toggle, refresh, export;
    private TextView state, log;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(R.string.diagnostics_title);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);
        TextView warning = new TextView(this);
        warning.setText(R.string.diagnostics_warning);
        layout.addView(warning);
        state = new TextView(this);
        layout.addView(state);
        toggle = new Button(this);
        toggle.setOnClickListener(v -> toggleCapture());
        layout.addView(toggle);
        refresh = new Button(this);
        refresh.setText(R.string.diagnostics_refresh);
        refresh.setOnClickListener(v -> refresh());
        layout.addView(refresh);
        export = new Button(this);
        export.setText(R.string.diagnostics_export);
        export.setOnClickListener(v -> chooseExport());
        layout.addView(export);
        ScrollView scroll = new ScrollView(this);
        log = new TextView(this);
        log.setTextIsSelectable(true);
        log.setTypeface(Typeface.MONOSPACE);
        log.setTextSize(12);
        scroll.addView(log);
        layout.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(layout);
        updateState();
        refresh();
    }
    private void updateState() {
        boolean enabled = AdvancedDiagnostics.enabled(this);
        toggle.setEnabled(AdvancedDiagnostics.supported());
        toggle.setText(enabled ? R.string.diagnostics_disable : R.string.diagnostics_enable);
        state.setText(!AdvancedDiagnostics.supported() ? R.string.diagnostics_unsupported :
                enabled ? R.string.diagnostics_enabled : R.string.diagnostics_disabled);
    }
    private void toggleCapture() {
        if (AdvancedDiagnostics.enabled(this)) {
            changeCapture(false);
        } else {
            new AlertDialog.Builder(this).setTitle(R.string.diagnostics_enable)
                    .setMessage(R.string.diagnostics_warning)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok, (d, w) -> changeCapture(true)).show();
        }
    }
    private void changeCapture(boolean enable) {
        try { AdvancedDiagnostics.setEnabled(getApplicationContext(), enable); }
        catch (Exception e) { Toast.makeText(this, R.string.diagnostics_error, Toast.LENGTH_LONG).show(); }
        updateState();
        refresh();
    }
    private void refresh() {
        refresh.setEnabled(false);
        new Thread(() -> {
            String value;
            try { value = AdvancedDiagnostics.preview(getApplicationContext()); }
            catch (Exception e) { value = getString(R.string.diagnostics_error); }
            final String snapshot = value;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                log.setText(snapshot);
                refresh.setEnabled(true);
                updateState();
            });
        }, "mojo-diagnostics-preview").start();
    }
    private void chooseExport() {
        new AlertDialog.Builder(this).setTitle(R.string.diagnostics_export)
                .setMessage(R.string.diagnostics_warning)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/zip");
                    intent.putExtra(Intent.EXTRA_TITLE, "MojoLauncher-diagnostics.zip");
                    try { startActivityForResult(intent, EXPORT); }
                    catch (RuntimeException e) { Toast.makeText(this, R.string.diagnostics_error, Toast.LENGTH_LONG).show(); }
                }).show();
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != EXPORT || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        export.setEnabled(false);
        new Thread(() -> {
            boolean success = false;
            try (OutputStream out = getContentResolver().openOutputStream(uri, "w")) {
                if (out == null) throw new IOException("No output stream");
                AdvancedDiagnostics.export(getApplicationContext(), out);
                success = true;
            } catch (Exception ignored) {}
            final boolean ok = success;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                export.setEnabled(true);
                Toast.makeText(this, ok ? R.string.diagnostics_export_ok : R.string.diagnostics_error, Toast.LENGTH_LONG).show();
            });
        }, "mojo-diagnostics-export").start();
    }
}
