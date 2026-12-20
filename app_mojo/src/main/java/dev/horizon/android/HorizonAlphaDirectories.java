package dev.horizon.android;

import java.io.File;

/** Never share Java Edition's instance or account data with the Rust client. */
final class HorizonAlphaDirectories {
    private HorizonAlphaDirectories() {}

    static File home(File parent) {
        File directory = new File(parent, "horizon-alpha");
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IllegalStateException("Cannot create Rust engine directory");
        }
        return directory;
    }
}
