package com.example.tecapp;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.widget.Toast;

/**
 * The team email, used both by "Email us" and by "Share a recording" so that both produce the
 * same message: same subject, greeting and phone/app details (plus the attachment name).
 */
final class ContactEmail {

    private ContactEmail() {}

    static String address(Context c) {
        return c.getString(R.string.contact_email);
    }

    static String subject(Context c) {
        return c.getString(R.string.contact_subject);
    }

    /** Email body; {@code attachmentName} adds a line naming the attached recording (or null). */
    static String body(Context c, String attachmentName) {
        String body = c.getString(R.string.contact_template,
                appVersion(c), Build.VERSION.RELEASE, Build.VERSION.SDK_INT,
                Build.MANUFACTURER + " " + Build.MODEL);
        if (attachmentName != null) body += "\n" + c.getString(R.string.contact_attachment_line, attachmentName);
        return body;
    }

    /** Opens a new email to the team; copies the address if there's no email app. */
    static void compose(Activity activity) {
        Intent intent = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
                .putExtra(Intent.EXTRA_EMAIL, new String[]{address(activity)})
                .putExtra(Intent.EXTRA_SUBJECT, subject(activity))
                .putExtra(Intent.EXTRA_TEXT, body(activity, null));
        try {
            activity.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            activity.getSystemService(ClipboardManager.class)
                    .setPrimaryClip(ClipData.newPlainText("email", address(activity)));
            Toast.makeText(activity, activity.getString(R.string.contact_no_email_app, address(activity)),
                    Toast.LENGTH_LONG).show();
        }
    }

    private static String appVersion(Context c) {
        try {
            PackageInfo info = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return info.versionName + " (" + info.getLongVersionCode() + ")";
        } catch (PackageManager.NameNotFoundException e) {
            return "unknown";
        }
    }
}
