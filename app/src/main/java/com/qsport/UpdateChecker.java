package com.qsport;

import android.os.Handler;
import android.os.Looper;

import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Finds the newest GitHub release. It reads where /releases/latest redirects to, which needs no API token
 * and isn't affected by the GitHub API's rate limit. Drafts and pre-releases are skipped by GitHub.
 */
final class UpdateChecker {

    static final String LATEST_URL = "https://github.com/ysyhass/QsPort6/releases/latest";

    interface Callback {
        /** @param tag the latest release tag (e.g. "v4.4"), or null if the check failed. */
        void onResult(String tag);
    }

    static void check(final Callback callback) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() { @Override public void run() {
            String found = null;
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(LATEST_URL).openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                c.setRequestMethod("HEAD");
                String location = c.getHeaderField("Location");
                if (location != null && location.contains("/releases/tag/")) {
                    found = location.substring(location.lastIndexOf('/') + 1);
                }
            } catch (Exception ignored) {
                // offline or GitHub unreachable: reported as a failed check
            } finally {
                if (c != null) c.disconnect();
            }
            final String tag = found;
            main.post(new Runnable() { @Override public void run() { callback.onResult(tag); } });
        }}).start();
    }

    /** CHANGELOG.md as it was at that release, or null if it cannot be fetched. */
    static void changelog(final String tag, final Callback callback) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() { @Override public void run() {
            String found = null;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL("https://raw.githubusercontent.com/ysyhass/QsPort6/" + tag + "/CHANGELOG.md").openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                if (c.getResponseCode() == 200) found = read(c.getInputStream());
                c.disconnect();
            } catch (Exception ignored) { }
            final String text = found;
            main.post(new Runnable() { @Override public void run() { callback.onResult(text); } });
        }}).start();
    }

    static String read(java.io.InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }

    /** True if tag is a higher version than current. Compares number by number: 4.10.0 is newer than 4.9.0. */
    static boolean isNewer(String tag, String current) {
        int[] a = parse(tag), b = parse(current);
        for (int i = 0; i < 3; i++) {
            if (a[i] != b[i]) return a[i] > b[i];
        }
        return false;
    }

    private static int[] parse(String version) {
        int[] out = new int[3];
        String[] parts = version.replaceFirst("^[vV]", "").split("-")[0].split("\\.");
        for (int i = 0; i < parts.length && i < 3; i++) {
            try { out[i] = Integer.parseInt(parts[i].trim()); } catch (NumberFormatException ignored) { }
        }
        return out;
    }
}
