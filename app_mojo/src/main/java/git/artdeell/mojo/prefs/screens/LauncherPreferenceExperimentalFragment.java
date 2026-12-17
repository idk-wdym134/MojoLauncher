package git.artdeell.mojo.prefs.screens;

import android.os.Bundle;
import android.content.Intent;
import androidx.preference.Preference;
import git.artdeell.mojo.diagnostics.VirglDiagnosticActivity;

import androidx.preference.SwitchPreferenceCompat;

import git.artdeell.mojo.utils.GpuUtils;

import git.artdeell.mojo.R;

public class LauncherPreferenceExperimentalFragment extends LauncherPreferenceFragment {

    @Override
    public void onCreatePreferences(Bundle b, String str) {
        addPreferencesFromResource(R.xml.pref_experimental);
        SwitchPreferenceCompat sysmem = requirePreference("freedrenoSysmem", SwitchPreferenceCompat.class);
        SwitchPreferenceCompat ubwc = requirePreference("ubwcWorkaround", SwitchPreferenceCompat.class);
        boolean hasFreedreno = GpuUtils.getGlInfo().isAdreno();
        sysmem.setVisible(hasFreedreno);
        ubwc.setVisible(hasFreedreno);
        Preference virgl = new Preference(requireContext());
        virgl.setKey("virglModernDiagnostic");
        virgl.setTitle("VirGL Modern diagnostic");
        virgl.setSummary("Test Mesa Virpipe on ARM64 Android 11+ without launching Minecraft");
        virgl.setPersistent(false);
        virgl.setOnPreferenceClickListener(p -> {
            startActivity(new Intent(requireContext(), VirglDiagnosticActivity.class));
            return true;
        });
        getPreferenceScreen().addPreference(virgl);
    }
}
