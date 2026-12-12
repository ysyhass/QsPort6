
package com.qsport;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {

    private final int BG = Color.rgb(10, 14, 25);
    private final int CARD = Color.rgb(22, 29, 45);
    private final int WHITE = Color.rgb(245, 247, 255);
    private final int MUTED = Color.rgb(155, 168, 190);
    private final int ACCENT = Color.rgb(104, 126, 255);

    private int dp(float value) {
        return (int) (value * getResources()
                .getDisplayMetrics().density);
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setFontFeatureSettings("kern");
        return t;
    }

    private void bold(TextView t) {
        t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
    }

    private void addStep(LinearLayout parent, String number,
                         String heading, String description) {

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        card.setBackground(shape(CARD, 20));

        TextView badge = text(number, 17, WHITE);
        bold(badge);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(shape(ACCENT, 14));

        LinearLayout.LayoutParams bp =
                new LinearLayout.LayoutParams(dp(44), dp(44));
        card.addView(badge, bp);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), 0, 0, 0);

        TextView title = text(heading, 16, WHITE);
        bold(title);

        TextView body = text(description, 13, MUTED);
        body.setPadding(0, dp(5), 0, 0);
        body.setLineSpacing(dp(3), 1f);

        content.addView(title);
        content.addView(body);

        card.addView(content, new LinearLayout.LayoutParams(
                0, -2, 1f));

        LinearLayout.LayoutParams cp =
                new LinearLayout.LayoutParams(-1, -2);
        cp.bottomMargin = dp(12);

        parent.addView(card, cp);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(0);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(30), dp(22), dp(28));

        scroll.addView(root);

        TextView label = text("Made by @fijlowwwreal on tt & Claude", 11, ACCENT);
        bold(label);
        label.setLetterSpacing(0.12f);
        root.addView(label);

        TextView title = text("Quick Settings", 32, WHITE);
        bold(title);

        LinearLayout.LayoutParams tp =
                new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = dp(12);
        root.addView(title, tp);

        TextView subtitle = text(
            "A One UI 9 System UI modification, "
            + "with experimental support for One UI 7 and 8.",
            14, MUTED);
        subtitle.setPadding(0, dp(8), 0, 0);
        root.addView(subtitle);
        
        addCompatibilityCard(root);
        
        TextView warning = text(
                "IMPORTANT COMPATIBILITY NOTICE\n\n"
                + "One UI 9 is the primary development and testing target. "
                + "One UI 7 and 8 are supported experimentally and have "
                + "not been fully tested.\n\n"
                + "Some features may be unresponsive, incorrectly styled, "
                + "or incompatible on older One UI versions.\n\n"
                + "One UI 6 and older, as well as non-One UI devices, "
                + "are unsupported and will not receive any hooks.",
                13, MUTED);
        
        warning.setPadding(dp(18), dp(18), dp(18), dp(18));
        warning.setBackground(shape(CARD, 18));
        
        LinearLayout.LayoutParams wp =
                new LinearLayout.LayoutParams(-1, -2);
        wp.topMargin = dp(16);
        
        root.addView(warning, wp);

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(22), dp(22), dp(22), dp(22));
        hero.setBackground(shape(Color.rgb(37, 48, 88), 24));

        TextView heroLabel = text("MODULE OVERVIEW", 11,
                Color.rgb(181, 194, 255));
        bold(heroLabel);

        TextView heroTitle = text("Your panel.\nOld Samsung's style.", 27, WHITE);
        bold(heroTitle);
        heroTitle.setPadding(0, dp(12), 0, dp(8));
        
        TextView heroBody = text(
                "Specifically developed targeting One UI 9 System UI. "
                + "Tested exclusively on One UI 9.",
                14, Color.rgb(207, 216, 245));
        heroBody.setLineSpacing(dp(4), 1f);

        hero.addView(heroLabel);
        hero.addView(heroTitle);
        hero.addView(heroBody);

        LinearLayout.LayoutParams hp =
                new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = dp(26);
        hp.bottomMargin = dp(28);
        root.addView(hero, hp);

        TextView section = text("GETTING STARTED", 12, MUTED);
        bold(section);
        section.setLetterSpacing(0.1f);
        root.addView(section);

        LinearLayout.LayoutParams sp =
                new LinearLayout.LayoutParams(-1, -2);
        sp.bottomMargin = dp(16);
        section.setLayoutParams(sp);

        addStep(root, "01", "Enable the module",
                "Activate this module in LSPosed / Vector.");

        addStep(root, "02", "Configure the scope",
                "Select System UI as the target application.");

        addStep(root, "03", "Restart System UI",
                "Restart System UI or reboot your device "
                + "to apply the changes.");

        TextView featuresTitle = text("WHAT GETS CUSTOMIZED",
                12, MUTED);
        bold(featuresTitle);
        featuresTitle.setLetterSpacing(0.1f);

        LinearLayout.LayoutParams fp =
                new LinearLayout.LayoutParams(-1, -2);
        fp.topMargin = dp(18);
        fp.bottomMargin = dp(14);
        root.addView(featuresTitle, fp);

        TextView features = text(
                "✦  Corner radii and panel shapes\n\n"
                + "✦  Quick Settings tile dimensions\n\n"
                + "✦  Icon and text sizes\n\n"
                + "✦  Brightness slider styling\n\n"
                + "✦  Colors and visual appearance",
                14, WHITE);

        features.setPadding(dp(20), dp(20), dp(20), dp(20));
        features.setBackground(shape(CARD, 20));
        features.setLineSpacing(dp(3), 1f);
        root.addView(features);

        TextView footer = text(
                "Changes apply through the installed module.",
                11, MUTED);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(30), 0, dp(8));
        root.addView(footer);
        
        if (getActionBar() != null) {
            getActionBar().hide();
        }
        
        setContentView(scroll);
    }
    
    private void addCompatibilityCard(LinearLayout parent) {
        int status = OneUICompatibility.getStatus();
    
        int statusColor;
        String heading;
    
        switch (status) {
            case OneUICompatibility.SUPPORTED:
                statusColor = Color.rgb(82, 210, 145);
                heading = "Primary target · One UI 9";
                break;
    
            case OneUICompatibility.EXPERIMENTAL:
                statusColor = Color.rgb(255, 190, 85);
                heading = "Experimental compatibility";
                break;
    
            default:
                statusColor = Color.rgb(255, 105, 105);
                heading = "Unsupported device";
                break;
        }
    
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(20), dp(20), dp(20));
        card.setBackground(shape(CARD, 20));
    
        TextView detected = text("DEVICE COMPATIBILITY", 11, MUTED);
        bold(detected);
    
        TextView version = text(
                OneUICompatibility.getVersionName(),
                23, WHITE);
        bold(version);
        version.setPadding(0, dp(12), 0, dp(6));
    
        TextView statusText = text(heading, 14, statusColor);
        bold(statusText);
    
        TextView description = text(
                OneUICompatibility.getCompatibilityMessage(),
                13, MUTED);
        description.setPadding(0, dp(12), 0, 0);
        description.setLineSpacing(dp(4), 1f);
    
        card.addView(detected);
        card.addView(version);
        card.addView(statusText);
        card.addView(description);
    
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(22);
    
        parent.addView(card, params);
    }
}
