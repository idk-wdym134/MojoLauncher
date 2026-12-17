package git.artdeell.mojo.prefs.screens;

import android.os.Bundle;
import android.widget.Toast;
import git.artdeell.mojo.vulkan.BasaltDriver;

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
        SwitchPreferenceCompat basalt = new SwitchPreferenceCompat(requireContext());
        basalt.setKey("experimentalBasalt");
        basalt.setTitle(R.string.basalt_driver_title);
        basalt.setSummary(R.string.basalt_driver_summary);
        basalt.setDefaultValue(false);
        basalt.setOnPreferenceChangeListener((preference, value) -> {
            if (Boolean.TRUE.equals(value) && !BasaltDriver.available(requireContext())) {
                Toast.makeText(requireContext(), R.string.basalt_driver_install, Toast.LENGTH_LONG).show();
                return false;
            }
            return true;
        });
        getPreferenceScreen().addPreference(basalt);
    }
}
