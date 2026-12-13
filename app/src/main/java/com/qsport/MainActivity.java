package com.qsport;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;

public class MainActivity extends Activity {

    private int dp(float v) { return Ui.dp(this, v); }

    private String latestTag;
    private boolean checking, checkFailed;
    private LinearLayout updateCard;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        if (getActionBar() != null) getActionBar().hide();
    }

    @Override
    protected void onResume() {
        super.onResume();
        build(); // refresh the status after coming back from the editor / LSPosed
        if (latestTag == null) checkForUpdate();
    }

    private void build() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Ui.BG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(30), dp(22), dp(28));
        scroll.addView(root);

        // ---- header ----
        TextView credit = Ui.bold(Ui.text(this, "Made by @fijlowwwreal on tt & Claude", 11, Ui.ACCENT));
        credit.setLetterSpacing(0.12f);
        root.addView(credit);

        TextView title = Ui.bold(Ui.text(this, "QSPort6", 34, Ui.WHITE));
        root.addView(title, Ui.lp(this, Ui.MATCH, Ui.WRAP, 10, 0));

        TextView subtitle = Ui.text(this, "The One UI 6 quick settings panel for One UI 9.", 15, Ui.MUTED);
        subtitle.setPadding(0, dp(6), 0, dp(22));
        root.addView(subtitle);

        // ---- status ----
        updateCard = Ui.card(this, Ui.CARD, 20, 20);
        root.addView(updateCard, Ui.lp(this, Ui.MATCH, Ui.WRAP, 0, 12));
        showUpdateState();
        addModuleStatus(root);
        addCompatibility(root);

        // ---- where the tile editor lives ----
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(22), dp(22), dp(22), dp(22));
        info.setBackground(Ui.shape(this, Ui.ACCENT_SOFT, 24));
        TextView il = Ui.bold(Ui.text(this, "TILE EDITOR", 11, Color.rgb(181, 194, 255)));
        il.setLetterSpacing(0.1f);
        TextView it = Ui.bold(Ui.text(this, "Now inside quick settings", 22, Ui.WHITE));
        it.setPadding(0, dp(10), 0, dp(6));
        TextView ib = Ui.text(this, "Pull down the quick settings panel and tap the pencil button to add, move or remove tiles "
                + "and change the grid size.", 14, Color.rgb(207, 216, 245));
        ib.setLineSpacing(dp(3), 1f);
        info.addView(il);
        info.addView(it);
        info.addView(ib);
        root.addView(info, Ui.lp(this, Ui.MATCH, Ui.WRAP, 16, 26));

        // ---- blur type ----
        LinearLayout blur = Ui.card(this, Ui.CARD, 20, 20);
        android.widget.Switch sw = new android.widget.Switch(this);
        sw.setText("Use Android blur");
        sw.setTextSize(18);
        sw.setTextColor(Ui.WHITE);
        final SharedPreferences bp = getSharedPreferences(GridConfig.PREFS, MODE_PRIVATE);
        sw.setChecked(GridConfig.load(bp).androidBlur);
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                GridConfig c = GridConfig.load(bp);
                c.androidBlur = on;
                c.save(bp);
                getContentResolver().notifyChange(GridConfig.URI, null);
            }
        });
        TextView bt = Ui.text(this, "Sometimes Android blur looks better than Samsung’s. This changes the blur behind quick settings, "
                + "notifications and the tile editor. Pull the panel down again to see it.", 13, Ui.MUTED);
        bt.setPadding(0, dp(8), 0, 0);
        blur.addView(sw);
        blur.addView(bt);
        root.addView(blur, Ui.lp(this, Ui.MATCH, Ui.WRAP, 0, 26));

        // ---- getting started ----
        root.addView(Ui.label(this, "GETTING STARTED"), Ui.lp(this, Ui.WRAP, Ui.WRAP, 0, 14));
        addStep(root, "01", "Enable the module", "Turn on QSPort6 in LSPosed (recommended) or Vector.");
        addStep(root, "02", "Choose the scope", "Select System UI as the target app.");
        addStep(root, "03", "Restart System UI", "Restart System UI or reboot, then pull down the quick settings panel.");

        // ---- what you get ----
        root.addView(Ui.label(this, "WHAT YOU GET"), Ui.lp(this, Ui.WRAP, Ui.WRAP, 14, 14));
        LinearLayout features = Ui.card(this, Ui.CARD, 20, 20);
        String[][] items = {
                {"Quick settings panel", "The One UI 6 layout: wide tiles, a paged tile card, brightness card and bottom tiles."},
                {"Samsung brightness bar", "The same rounded slider and menu as the notification panel."},
                {"One UI 6 look", "Corner radii, tile sizes, icons, text sizes and colors from One UI 6."},
                {"Gestures", "Swipe up to go back to the notification panel. Edit, power and settings buttons work."},
        };
        for (int i = 0; i < items.length; i++) {
            TextView h = Ui.bold(Ui.text(this, items[i][0], 15, Ui.WHITE));
            TextView d = Ui.text(this, items[i][1], 13, Ui.MUTED);
            d.setLineSpacing(dp(2), 1f);
            d.setPadding(0, dp(3), 0, dp(i == items.length - 1 ? 0 : 14));
            features.addView(h);
            features.addView(d);
        }
        root.addView(features);

        // ---- notice ----
        TextView notice = Ui.text(this, "One UI 9 is the primary target and the only version this is tested on. "
                + "One UI 7 and 8 are experimental. One UI 6 and older, and non-One UI devices, are not supported and get no hooks. "
                + "Expect bugs. LSPosed is recommended because it enters safe mode automatically if System UI breaks.",
                12, Ui.MUTED);
        notice.setLineSpacing(dp(3), 1f);
        notice.setPadding(dp(18), dp(16), dp(18), dp(16));
        notice.setBackground(Ui.shape(this, Ui.CARD, 18));
        root.addView(notice, Ui.lp(this, Ui.MATCH, Ui.WRAP, 22, 0));

        TextView footer = Ui.text(this, "QSPort6 v" + versionName(), 11, Ui.MUTED);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(26), 0, dp(6));
        root.addView(footer);

        setContentView(scroll);
    }

    private void checkForUpdate() {
        if (checking) return;
        checking = true;
        checkFailed = false;
        showUpdateState();
        UpdateChecker.check(new UpdateChecker.Callback() {
            @Override public void onResult(String tag) {
                checking = false;
                checkFailed = tag == null;
                if (tag != null) latestTag = tag;
                showUpdateState();
            }
        });
    }

    private void showUpdateState() {
        if (updateCard == null) return;
        updateCard.removeAllViews();
        final boolean available = latestTag != null && UpdateChecker.isNewer(latestTag, versionName());

        TextView l = Ui.bold(Ui.text(this, "UPDATES", 11, Ui.MUTED));
        l.setLetterSpacing(0.1f);
        String heading = checking ? "Checking GitHub…"
                : available ? latestTag + " is available"
                : checkFailed ? "Couldn’t check for updates"
                : "You’re up to date";
        TextView h = Ui.bold(Ui.text(this, heading, 22, available ? Ui.GREEN : Ui.WHITE));
        h.setPadding(0, dp(10), 0, dp(4));
        TextView d = Ui.text(this, "Installed: v" + versionName(), 13, Ui.MUTED);
        updateCard.addView(l);
        updateCard.addView(h);
        updateCard.addView(d);
        if (checking) return;

        TextView button = Ui.button(this, available ? "Download from GitHub" : "Check again", Ui.ACCENT, Ui.WHITE);
        button.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            if (!available) { checkForUpdate(); return; }
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(UpdateChecker.LATEST_URL)));
            } catch (Throwable t) {
                android.widget.Toast.makeText(MainActivity.this, "No browser found", android.widget.Toast.LENGTH_SHORT).show();
            }
        }});
        updateCard.addView(button, Ui.lp(this, Ui.MATCH, Ui.WRAP, 16, 0));
    }

    private String versionName() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (Throwable t) { return "?"; }
    }

    private void addModuleStatus(LinearLayout parent) {
        SharedPreferences p = getSharedPreferences(GridConfig.PREFS, MODE_PRIVATE);
        int count = 0;
        try { count = new JSONArray(p.getString(GridConfig.KEY_TILES, "[]")).length(); } catch (Throwable ignored) { }
        long at = p.getLong(GridConfig.KEY_TILES_AT, 0);

        boolean active = count > 0 && at > 0;
        LinearLayout card = Ui.card(this, Ui.CARD, 20, 20);
        TextView l = Ui.bold(Ui.text(this, "MODULE STATUS", 11, Ui.MUTED));
        l.setLetterSpacing(0.1f);
        TextView h = Ui.bold(Ui.text(this, active ? "Active in System UI" : "Waiting for System UI", 22, Ui.WHITE));
        h.setPadding(0, dp(10), 0, dp(4));
        TextView s = Ui.bold(Ui.text(this, active ? count + " tiles synced · "
                + DateUtils.getRelativeTimeSpanString(at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
                : "Not seen yet", 13, active ? Ui.GREEN : Ui.AMBER));
        TextView d = Ui.text(this, active ? "The module is running and reading your tiles."
                : "Enable the module, restart System UI and open the quick settings panel once.", 13, Ui.MUTED);
        d.setPadding(0, dp(8), 0, 0);
        d.setLineSpacing(dp(3), 1f);
        card.addView(l);
        card.addView(h);
        card.addView(s);
        card.addView(d);
        parent.addView(card, Ui.lp(this, Ui.MATCH, Ui.WRAP, 0, 12));
    }

    private void addCompatibility(LinearLayout parent) {
        int status = OneUICompatibility.getStatus();
        int color;
        String heading;
        switch (status) {
            case OneUICompatibility.SUPPORTED:
                color = Ui.GREEN; heading = "Primary target · One UI 9"; break;
            case OneUICompatibility.EXPERIMENTAL:
                color = Ui.AMBER; heading = "Experimental compatibility"; break;
            default:
                color = Ui.RED; heading = "Unsupported device"; break;
        }
        LinearLayout card = Ui.card(this, Ui.CARD, 20, 20);
        TextView l = Ui.bold(Ui.text(this, "DEVICE", 11, Ui.MUTED));
        l.setLetterSpacing(0.1f);
        TextView v = Ui.bold(Ui.text(this, OneUICompatibility.getVersionName(), 22, Ui.WHITE));
        v.setPadding(0, dp(10), 0, dp(4));
        TextView s = Ui.bold(Ui.text(this, heading, 13, color));
        TextView d = Ui.text(this, OneUICompatibility.getCompatibilityMessage(), 13, Ui.MUTED);
        d.setPadding(0, dp(8), 0, 0);
        d.setLineSpacing(dp(3), 1f);
        card.addView(l);
        card.addView(v);
        card.addView(s);
        card.addView(d);
        parent.addView(card);
    }

    private void addStep(LinearLayout parent, String number, String heading, String description) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        card.setBackground(Ui.shape(this, Ui.CARD, 20));

        TextView badge = Ui.bold(Ui.text(this, number, 16, Ui.WHITE));
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(Ui.shape(this, Ui.ACCENT, 14));
        card.addView(badge, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), 0, 0, 0);
        TextView t = Ui.bold(Ui.text(this, heading, 16, Ui.WHITE));
        TextView d = Ui.text(this, description, 13, Ui.MUTED);
        d.setPadding(0, dp(4), 0, 0);
        d.setLineSpacing(dp(3), 1f);
        content.addView(t);
        content.addView(d);
        card.addView(content, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));

        parent.addView(card, Ui.lp(this, Ui.MATCH, Ui.WRAP, 0, 12));
    }
}
