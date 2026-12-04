package tap.home.order

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle

/** The system asks the person to confirm. This screen only forwards that dialog. */
class InstallResultActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val status = intent.getIntExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, -1)
        if (status == android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirm = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_INTENT)
            }
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(confirm)
            }
        } else {
            // The build picture stays up unless the order screen is told the dialog finished.
            val back = Intent(this, MainActivity::class.java)
            back.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            back.putExtra("installDone", true)
            back.putExtra("installed", status == android.content.pm.PackageInstaller.STATUS_SUCCESS)
            startActivity(back)
        }
        finish()
    }
}
