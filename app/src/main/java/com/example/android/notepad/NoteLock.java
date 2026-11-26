package com.example.android.notepad;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;

final class NoteLock {
    private NoteLock() {}

    static boolean request(Activity activity, int request, Runnable onUnavailable) {
        if (Build.VERSION.SDK_INT < 21) {
            FolderDialogs.feedback(activity, R.string.lock_unavailable);
            onUnavailable.run();
            return false;
        }
        KeyguardManager keyguard = (KeyguardManager) activity.getSystemService(Activity.KEYGUARD_SERVICE);
        Intent confirm = keyguard == null ? null
                : keyguard.createConfirmDeviceCredentialIntent(activity.getString(R.string.verify_device), null);
        if (confirm == null) {
            AlertDialog dialog = new AlertDialog.Builder(activity).setTitle(R.string.verify_device)
                    .setMessage(R.string.screen_lock_needed).setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.open_settings, (ignored, which) -> {
                        try {
                            activity.startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
                        } catch (ActivityNotFoundException error) {
                            FolderDialogs.feedback(activity, R.string.lock_unavailable);
                        }
                    }).create();
            dialog.setOnDismissListener(ignored -> onUnavailable.run());
            dialog.show();
            return false;
        }
        try {
            activity.startActivityForResult(confirm, request);
            return true;
        } catch (ActivityNotFoundException error) {
            FolderDialogs.feedback(activity, R.string.lock_unavailable);
            onUnavailable.run();
            return false;
        }
    }
}
